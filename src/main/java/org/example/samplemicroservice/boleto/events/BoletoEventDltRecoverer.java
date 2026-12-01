package org.example.samplemicroservice.boleto.events;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.TopicPartition;
import org.example.samplemicroservice.boleto.application.BoletoTelemetry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.ConsumerRecordRecoverer;

class BoletoEventDltRecoverer implements ConsumerRecordRecoverer {
    private static final Logger LOGGER = LoggerFactory.getLogger(BoletoEventDltRecoverer.class);
    private static final int DLT_ATTEMPTS = 3;
    private final KafkaTemplate<String, String> kafka;
    private final KafkaListenerEndpointRegistry registry;
    private final BoletoTelemetry telemetry;
    private final Clock clock;
    private final String dltTopic;

    BoletoEventDltRecoverer(
            KafkaTemplate<String, String> kafka,
            KafkaListenerEndpointRegistry registry,
            BoletoTelemetry telemetry,
            Clock clock,
            String dltTopic) {
        this.kafka = kafka;
        this.registry = registry;
        this.telemetry = telemetry;
        this.clock = clock;
        this.dltTopic = dltTopic;
    }

    @Override
    public void accept(ConsumerRecord<?, ?> record, Exception exception) {
        var value = record.value() == null ? null : record.value().toString();
        var key = record.key() == null ? null : record.key().toString();
        var producer = new ProducerRecord<String, String>(dltTopic, record.partition(), key, value);
        var category = category(exception);
        producer.headers().add("bpl.dlt.source.topic", record.topic().getBytes(StandardCharsets.UTF_8));
        producer.headers()
                .add("bpl.dlt.source.partition", Integer.toString(record.partition()).getBytes(StandardCharsets.UTF_8));
        producer.headers()
                .add("bpl.dlt.source.offset", Long.toString(record.offset()).getBytes(StandardCharsets.UTF_8));
        producer.headers().add("bpl.dlt.failure.category", category.getBytes(StandardCharsets.UTF_8));
        var attemptCount =
                category.startsWith("MALFORMED_JSON") || category.startsWith("INVALID_REQUIRED_FIELD") ? "1" : "4";
        producer.headers().add("bpl.dlt.attempt.count", attemptCount.getBytes(StandardCharsets.UTF_8));
        producer.headers()
                .add(
                        "bpl.dlt.failure.time",
                        clock.instant().atOffset(ZoneOffset.UTC).toString().getBytes(StandardCharsets.UTF_8));
        var replay = record.headers().lastHeader(KafkaDltReplay.REQUEST_HEADER);
        if (replay != null && replay.value() != null && replay.value().length == 36) {
            try {
                var request = UUID.fromString(new String(replay.value(), StandardCharsets.US_ASCII));
                producer.headers()
                        .add(KafkaDltReplay.REQUEST_HEADER, request.toString().getBytes(StandardCharsets.US_ASCII));
            } catch (IllegalArgumentException invalid) {
                // Forward only a valid replay request identifier.
            }
        }

        Exception transferFailure = null;
        for (int attempt = 1; attempt <= DLT_ATTEMPTS; attempt++) {
            try {
                var receipt = kafka.send(producer).get(2500, TimeUnit.MILLISECONDS).getRecordMetadata();
                LOGGER.info(
                        "Dead-letter record published: partition={} offset={}", receipt.partition(), receipt.offset());
                telemetry.count("kafka.consumer.dlt.published");
                return;
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                transferFailure = interrupted;
                break;
            } catch (ExecutionException | TimeoutException | KafkaException sendFailure) {
                transferFailure = sendFailure;
            }
            if (attempt < DLT_ATTEMPTS) {
                try {
                    Thread.sleep(attempt == 1 ? 2000L : 4000L);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    transferFailure = interrupted;
                    break;
                }
            }
        }

        telemetry.count("kafka.consumer.dlt.transfer.failures");
        var partition = new TopicPartition(record.topic(), record.partition());
        registry.getListenerContainers().forEach(container -> container.pausePartition(partition));
        throw new DltTransferException("Dead-letter publication exhausted", transferFailure);
    }

    private String category(Exception exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof BoletoEventValidationException validation) {
                return validation.category();
            }
        }
        return "APPLICATION_FAILURE";
    }

    private static class DltTransferException extends RuntimeException {
        DltTransferException(String message, Exception cause) {
            super(message, cause);
        }
    }
}
