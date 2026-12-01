package org.example.samplemicroservice.boleto.events;

import java.nio.charset.StandardCharsets;
import java.sql.Types;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.apache.kafka.clients.consumer.CloseOptions;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.OffsetOutOfRangeException;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.TopicPartition;
import org.example.samplemicroservice.boleto.application.BoletoTelemetry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@Service
@ConditionalOnProperty(name = "bpl.events.enabled", havingValue = "true")
class KafkaDltReplay {
    static final String REQUEST_HEADER = "bpl.replay.request.id";
    private static final Duration LOOKUP_TIMEOUT = Duration.ofSeconds(4);
    private static final String READ_AUDIT =
            """
            select r.*, exists (select 1 from processed_boleto_event p
                where p.event_id = r.event_id) as processed
            from kafka_replay_audit r where r.request_id = :id
            """;

    private final ConsumerFactory<String, String> consumers;
    private final KafkaTemplate<String, String> kafka;
    private final JdbcClient jdbc;
    private final ObjectMapper json;
    private final Clock clock;
    private final BoletoTelemetry telemetry;
    private final TransactionTemplate transactions;
    private final String sourceTopic;
    private final String dltTopic;

    KafkaDltReplay(
            ConsumerFactory<String, String> consumers,
            KafkaTemplate<String, String> kafka,
            JdbcClient jdbc,
            ObjectMapper json,
            Clock clock,
            BoletoTelemetry telemetry,
            PlatformTransactionManager manager,
            @Value("${bpl.events.topic}") String sourceTopic,
            @Value("${bpl.events.dlt-topic}") String dltTopic) {
        this.consumers = consumers;
        this.kafka = kafka;
        this.jdbc = jdbc;
        this.json = json;
        this.clock = clock;
        this.telemetry = telemetry;
        this.transactions = new TransactionTemplate(manager);
        this.transactions.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.transactions.setTimeout(12);
        this.sourceTopic = sourceTopic;
        this.dltTopic = dltTopic;
    }

    ReplayStatus replay(UUID id, String subject, int partition, long offset) {
        if (partition < 0 || offset < 0 || subject == null || subject.isBlank() || subject.length() > 255) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid replay request");
        }
        var existing = find(id, false);
        if (existing != null) {
            verifyRequest(existing, partition, offset);
            if (existing.brokerConfirmedAt() != null) {
                return existing;
            }
        }
        var record = readDeadLetter(partition, offset);
        var origin = verifyDeadLetter(record);
        transactions.executeWithoutResult(transaction -> {
            int inserted =
                    jdbc.sql(
                                    """
                                    insert into kafka_replay_audit
                                      (request_id, operator_subject, dlt_topic, dlt_partition, dlt_offset,
                                       source_topic, source_partition, source_offset, event_id, requested_at)
                                    values (:id, :subject, :dlt, :partition, :offset, :source,
                                            :sourcePartition, :sourceOffset, :event, :now)
                                    on conflict (request_id) do nothing
                                    """)
                            .param("id", id)
                            .param("subject", subject)
                            .param("dlt", dltTopic)
                            .param("partition", partition)
                            .param("offset", offset)
                            .param("source", sourceTopic)
                            .param("sourcePartition", origin.partition())
                            .param("sourceOffset", origin.offset())
                            .param("event", origin.eventId())
                            .param("now", now())
                            .update();
            if (inserted == 1) {
                telemetry.countAfterCommit("kafka.replay.accepted");
            }
        });
        ReplayStatus status =
                transactions.execute(transaction -> {
                    var current = find(id, true);
                    verifyRequest(current, partition, offset);
                    if (current.sourcePartition() != origin.partition()
                            || current.sourceOffset() != origin.offset()
                            || !current.eventId().equals(origin.eventId())) {
                        throw new ResponseStatusException(HttpStatus.CONFLICT, "Recorded replay identity differs");
                    }
                    if (current.brokerConfirmedAt() != null) {
                        return current;
                    }
                    var message = new ProducerRecord<>(sourceTopic, record.key(), record.value());
                    message.headers().add(REQUEST_HEADER, id.toString().getBytes(StandardCharsets.US_ASCII));
                    var attemptedAt = now();
                    boolean confirmed = send(message);
                    jdbc.sql(
                                    """
                                    update kafka_replay_audit
                                    set attempts = attempts + 1, last_attempt_at = :attempt, last_operator_subject = :subject,
                                        broker_confirmed_at = :confirmed
                                    where request_id = :id
                                    """)
                            .param("attempt", attemptedAt)
                            .param("subject", subject)
                            .param("confirmed", confirmed ? now() : null, Types.TIMESTAMP_WITH_TIMEZONE)
                            .param("id", id)
                            .update();
                    telemetry.countAfterCommit(confirmed ? "kafka.replay.confirmed" : "kafka.replay.unconfirmed");
                    return find(id, false);
                });
        if (status.brokerConfirmedAt() == null) {
            throw unavailable();
        }
        return status;
    }

    ReplayStatus status(UUID id) {
        var status = find(id, false);
        if (status == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Replay request not found");
        }
        return status;
    }

    private ConsumerRecord<String, String> readDeadLetter(int partition, long offset) {
        var properties = new Properties();
        properties.setProperty(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "none");
        properties.setProperty(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, "false");
        properties.setProperty(ConsumerConfig.MAX_POLL_RECORDS_CONFIG, "1");
        var target = new TopicPartition(dltTopic, partition);
        try {
            return readDeadLetter(target, offset, properties);
        } catch (OffsetOutOfRangeException exception) {
            throw missingRecord();
        } catch (org.apache.kafka.common.KafkaException | org.springframework.kafka.KafkaException exception) {
            throw unavailable();
        }
    }

    private ConsumerRecord<String, String> readDeadLetter(TopicPartition target, long offset, Properties properties) {
        var reader = consumers.createConsumer(null, "bpl-dlt-replay", null, properties);
        try {
            if (reader.partitionsFor(dltTopic, LOOKUP_TIMEOUT).stream()
                            .noneMatch(info -> info.partition() == target.partition())
                    || offset >= reader.endOffsets(List.of(target), LOOKUP_TIMEOUT).get(target)) {
                throw missingRecord();
            }
            reader.assign(List.of(target));
            reader.seek(target, offset);
            long deadline = System.nanoTime() + LOOKUP_TIMEOUT.toNanos();
            while (System.nanoTime() < deadline) {
                for (var record : reader.poll(Duration.ofMillis(200)).records(target)) {
                    if (record.offset() != offset) {
                        throw missingRecord();
                    }
                    return record;
                }
            }
            throw unavailable();
        } finally {
            reader.close(CloseOptions.timeout(Duration.ofMillis(500)));
        }
    }

    private Origin verifyDeadLetter(ConsumerRecord<String, String> record) {
        try {
            var event = BoletoEventConsumer.parse(json, record.value());
            int partition = Integer.parseInt(header(record, "bpl.dlt.source.partition"));
            long offset = Long.parseLong(header(record, "bpl.dlt.source.offset"));
            if (!sourceTopic.equals(header(record, "bpl.dlt.source.topic"))
                    || partition != record.partition()
                    || offset < 0
                    || !event.aggregateId().toString().equals(record.key())
                    || !jdbc.sql(
                                    """
                                    select exists(select 1 from boleto_audit where event_id = :event
                                      and boleto_id = :aggregate and aggregate_version = :version
                                      and event_type = :type and correlation_id = :correlation)
                                    """)
                            .param("event", event.eventId())
                            .param("aggregate", event.aggregateId())
                            .param("version", event.aggregateVersion())
                            .param("type", event.eventType())
                            .param("correlation", event.correlationId())
                            .query(Boolean.class)
                            .single()) {
                throw unverifiable();
            }
            return new Origin(partition, offset, event.eventId());
        } catch (IllegalArgumentException exception) {
            throw unverifiable();
        }
    }

    private static String header(ConsumerRecord<?, ?> record, String name) {
        var value = record.headers().lastHeader(name);
        if (value == null || value.value() == null) {
            throw unverifiable();
        }
        return new String(value.value(), StandardCharsets.UTF_8);
    }

    private boolean send(ProducerRecord<String, String> message) {
        try {
            kafka.send(message).get(6, TimeUnit.SECONDS);
            return true;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return false;
        } catch (ExecutionException
                | TimeoutException
                | org.apache.kafka.common.KafkaException
                | org.springframework.kafka.KafkaException exception) {
            return false;
        }
    }

    private ReplayStatus find(UUID id, boolean lock) {
        return jdbc.sql(lock ? READ_AUDIT + " for update of r" : READ_AUDIT)
                .param("id", id)
                .query((row, index) ->
                        new ReplayStatus(
                                row.getObject("request_id", UUID.class),
                                row.getString("dlt_topic"),
                                row.getInt("dlt_partition"),
                                row.getLong("dlt_offset"),
                                row.getString("source_topic"),
                                row.getInt("source_partition"),
                                row.getLong("source_offset"),
                                row.getObject("event_id", UUID.class),
                                row.getInt("attempts"),
                                row.getObject("broker_confirmed_at", OffsetDateTime.class),
                                row.getBoolean("processed")))
                .optional()
                .orElse(null);
    }

    private void verifyRequest(ReplayStatus status, int partition, long offset) {
        if (!status.dltTopic().equals(dltTopic)
                || !status.sourceTopic().equals(sourceTopic)
                || status.dltPartition() != partition
                || status.dltOffset() != offset) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Replay request ID already used");
        }
    }

    private OffsetDateTime now() {
        return clock.instant().atOffset(ZoneOffset.UTC);
    }

    private static ResponseStatusException missingRecord() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Dead-letter record not found");
    }

    private static ResponseStatusException unverifiable() {
        return new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "Unverifiable dead-letter record");
    }

    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Kafka replay outcome unavailable");
    }

    private record Origin(int partition, long offset, UUID eventId) {}

    record ReplayStatus(
            UUID requestId,
            String dltTopic,
            int dltPartition,
            long dltOffset,
            String sourceTopic,
            int sourcePartition,
            long sourceOffset,
            UUID eventId,
            int attempts,
            OffsetDateTime brokerConfirmedAt,
            boolean processed) {}
}
