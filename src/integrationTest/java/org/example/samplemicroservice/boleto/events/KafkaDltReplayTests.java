package org.example.samplemicroservice.boleto.events;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.micrometer.core.instrument.MeterRegistry;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.example.samplemicroservice.boleto.IntegrationIdentity;
import org.example.samplemicroservice.boleto.PostgresIntegrationTest;
import org.example.samplemicroservice.boleto.application.BoletoLifecycle;
import org.example.samplemicroservice.boleto.application.BoletoService;
import org.example.samplemicroservice.boleto.application.IssuanceInput;
import org.example.samplemicroservice.boleto.domain.BoletoStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class KafkaDltReplayTests extends PostgresIntegrationTest {
    private static final String DATABASE = "bpl_replay_it";
    private static final String TOPIC = "boleto.replay-test.v1";
    private static final String DLT = TOPIC + ".dlt";
    private static final String PATH = "/api/v1/ops/kafka/replays/";
    private static final IntegrationIdentity IDENTITY;
    private static final KafkaContainer KAFKA = new KafkaContainer(DockerImageName.parse("apache/kafka:4.2.2"));

    static {
        try {
            IDENTITY = new IntegrationIdentity();
        } catch (Exception failure) {
            throw new ExceptionInInitializerError(failure);
        }
        Runtime.getRuntime().addShutdownHook(new Thread(IDENTITY::close, "replay-identity-stop"));
        KAFKA.start();
        Runtime.getRuntime().addShutdownHook(new Thread(KAFKA::stop, "kafka-replay-test-stop"));
        try (Admin admin = Admin.create(Map.of("bootstrap.servers", KAFKA.getBootstrapServers()))) {
            admin.createTopics(List.of(new NewTopic(TOPIC, 3, (short) 1), new NewTopic(DLT, 3, (short) 1)))
                    .all()
                    .get(30, TimeUnit.SECONDS);
        } catch (Exception exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }

    @Autowired private MockMvc http;
    @Autowired private KafkaDltReplay replay;
    @Autowired private KafkaTemplate<String, String> kafka;
    @Autowired private BoletoService issuance;
    @Autowired private BoletoLifecycle lifecycle;
    @Autowired private JdbcClient jdbc;
    @Autowired private Clock clock;
    @Autowired private ObjectMapper json;
    @Autowired private MeterRegistry meters;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", () -> postgresUrl(DATABASE));
        properties.add("spring.datasource.username", PostgresIntegrationTest::postgresUser);
        properties.add("spring.datasource.password", PostgresIntegrationTest::postgresPassword);
        properties.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
        properties.add("spring.kafka.properties[security.protocol]", () -> "PLAINTEXT");
        properties.add("spring.kafka.consumer.group-id", () -> "replay-it");
        properties.add("bpl.security.issuer", () -> IntegrationIdentity.ISSUER);
        properties.add("bpl.security.jwks", () -> IDENTITY.url() + "/jwks");
        properties.add("bpl.events.enabled", () -> true);
        properties.add("bpl.events.topic", () -> TOPIC);
        properties.add("bpl.events.dlt-topic", () -> DLT);
        properties.add("bpl.events.poll-delay", () -> "1h");
    }

    @Test
    void shouldReplayOnceForConcurrentRequestsAndExposeTheReceipt() throws Exception {
        var id = UUID.randomUUID();
        var boletoId = issueBoleto();
        var event = event(boletoId, "BOLETO_ISSUED");
        lifecycle.change(boletoId, BoletoStatus.PAGO);
        var paid = event(boletoId, "BOLETO_PAID");
        kafka.send(TOPIC, boletoId.toString(), json.writeValueAsString(paid)).get(10, TimeUnit.SECONDS);
        await().atMost(Duration.ofSeconds(20)).until(() -> receipts(paid.eventId()) == 1);
        long offset = deadLetter(boletoId.toString(), json.writeValueAsString(event));

        var accepted = meters.counter("bpl.kafka.replay.accepted");
        double before = accepted.count();
        var a = CompletableFuture.supplyAsync(() -> replay.replay(id, "operator-a", 0, offset));
        var b = CompletableFuture.supplyAsync(() -> replay.replay(id, "operator-a", 0, offset));
        assertThat(a.get(15, TimeUnit.SECONDS).attempts()).isEqualTo(1);
        assertThat(b.get(15, TimeUnit.SECONDS).attempts()).isEqualTo(1);
        assertThat(accepted.count()).isEqualTo(before + 1);
        await().atMost(Duration.ofSeconds(20)).until(() -> replay.status(id).processed());

        http.perform(get(PATH + id).header("Authorization", operator()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eventId").value(event.eventId().toString()))
                .andExpect(jsonPath("$.attempts").value(1))
                .andExpect(jsonPath("$.processed").value(true));
        http.perform(
                        put(PATH + id)
                                .header("Authorization", operator())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"partition\":0,\"offset\":" + (offset + 1) + "}"))
                .andExpect(status().isConflict());

        assertThat(receipts(event.eventId())).isEqualTo(1);
        assertThat(
                        jdbc.sql("select operator_subject from kafka_replay_audit where request_id = :id")
                                .param("id", id)
                                .query(String.class)
                                .single())
                .isEqualTo("operator-a");
        assertThat(
                        jdbc.sql("select count(*) from boleto_audit where boleto_id = :id")
                                .param("id", boletoId)
                                .query(Integer.class)
                                .single())
                .isEqualTo(2);
    }

    @Test
    void shouldSafelyRetryWhenBrokerAcknowledgesBeforeAuditConfirmationFails() throws Exception {
        var id = UUID.randomUUID();
        var boletoId = issueBoleto();
        var event = event(boletoId, "BOLETO_ISSUED");
        var offset = deadLetter(boletoId.toString(), json.writeValueAsString(event));
        var body = "{\"partition\":0,\"offset\":" + offset + "}";
        jdbc.sql(
                        "alter table kafka_replay_audit add constraint replay_test_no_confirmation "
                                + "check (broker_confirmed_at is null) not valid")
                .update();
        try {
            http.perform(
                            put(PATH + id)
                                    .header("Authorization", operator())
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(body))
                    .andExpect(status().isServiceUnavailable());
            await().atMost(Duration.ofSeconds(20)).until(() -> receipts(event.eventId()) == 1);
            assertThat(replay.status(id).brokerConfirmedAt()).isNull();
        } finally {
            jdbc.sql("alter table kafka_replay_audit drop constraint replay_test_no_confirmation").update();
        }
        var duplicates = meters.counter("bpl.events.duplicates");
        double before = duplicates.count();
        http.perform(
                        put(PATH + id)
                                .header("Authorization", operator())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.processed").value(true));
        await().atMost(Duration.ofSeconds(20)).until(() -> duplicates.count() > before);
        assertThat(receipts(event.eventId())).isEqualTo(1);
    }

    @Test
    void shouldRejectUnauthorizedMissingAndUnverifiableRecords() throws Exception {
        var id = UUID.randomUUID();
        var rejected = meters.counter("bpl.kafka.replay.rejected");
        double before = rejected.count();
        long offset = deadLetter("unverifiable-key", "{invalid");
        var body = "{\"partition\":0,\"offset\":" + offset + "}";
        http.perform(put(PATH + id).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        http.perform(
                        put(PATH + id)
                                .header("Authorization", "Bearer " + IDENTITY.token("boletos:audit", "boleto-api"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                .andExpect(status().isForbidden());
        http.perform(
                        put(PATH + id)
                                .header("Authorization", operator())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Unverifiable dead-letter record"));
        http.perform(
                        put(PATH + id)
                                .header("Authorization", operator())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"partition\":0,\"offset\":999999}"))
                .andExpect(status().isNotFound());
        http.perform(get(PATH + id).header("Authorization", operator())).andExpect(status().isNotFound());
        assertThat(rejected.count()).isEqualTo(before + 2);
    }

    private long deadLetter(String key, String value) throws Exception {
        var record = new ProducerRecord<>(DLT, 0, key, value);
        record.headers().add("bpl.dlt.source.topic", TOPIC.getBytes(StandardCharsets.UTF_8));
        record.headers().add("bpl.dlt.source.partition", "0".getBytes(StandardCharsets.UTF_8));
        record.headers().add("bpl.dlt.source.offset", "1".getBytes(StandardCharsets.UTF_8));
        return kafka.send(record).get(10, TimeUnit.SECONDS).getRecordMetadata().offset();
    }

    private UUID issueBoleto() {
        return issuance.issue(
                        UUID.randomUUID().toString(),
                        new IssuanceInput("replay-customer", new BigDecimal("12.34"), LocalDate.now(clock).plusDays(1)))
                .boleto()
                .id();
    }

    private BoletoEvent event(UUID boletoId, String type) {
        return jdbc.sql("select * from boleto_outbox where aggregate_id = :aggregate and event_type = :type")
                .param("aggregate", boletoId)
                .param("type", type)
                .query((row, index) ->
                        new BoletoEvent(
                                row.getObject("event_id", UUID.class),
                                type,
                                boletoId,
                                row.getObject("occurred_at", OffsetDateTime.class).toInstant(),
                                1,
                                row.getLong("aggregate_version"),
                                row.getString("correlation_id")))
                .single();
    }

    private int receipts(UUID eventId) {
        return jdbc.sql("select count(*) from processed_boleto_event where event_id = :id")
                .param("id", eventId)
                .query(Integer.class)
                .single();
    }

    private static String operator() throws Exception {
        return "Bearer " + IDENTITY.token("ops:kafka-replay", "boleto-api");
    }
}
