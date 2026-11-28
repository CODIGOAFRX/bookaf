package dev.pedrogomez.bookaf.adapter.out.outbox;

import dev.pedrogomez.bookaf.application.port.in.EventEnvelope;
import dev.pedrogomez.bookaf.application.port.in.RelayEventsUseCase;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.SimpleDriverDataSource;
import org.springframework.transaction.PlatformTransactionManager;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.DriverManager;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/** El relay contra PostgreSQL 17 real; la tabla {@code outbox} se crea aquí a mano según el contrato del Javadoc. */
@DisplayName("Relay del outbox")
@Testcontainers(disabledWithoutDocker = true) // sin Docker la clase se salta entera
class OutboxRelayTest {

    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    private static DataSource dataSource;
    private static PlatformTransactionManager transactionManager;
    private static JdbcClient jdbc;

    private final List<EventEnvelope> delivered = new CopyOnWriteArrayList<>();
    private final RelayEventsUseCase collector = delivered::add;

    @BeforeAll
    static void startDatabase() {
        POSTGRES.start();
        dataSource = new SimpleDriverDataSource(new org.postgresql.Driver(), POSTGRES.getJdbcUrl(),
                POSTGRES.getUsername(), POSTGRES.getPassword());
        transactionManager = new DataSourceTransactionManager(dataSource);
        jdbc = JdbcClient.create(dataSource);
        jdbc.sql("""
                CREATE TABLE outbox (
                    id           BIGSERIAL    PRIMARY KEY,
                    event_id     VARCHAR(100) NOT NULL,
                    type         VARCHAR(64)  NOT NULL,
                    occurred_at  TIMESTAMPTZ  NOT NULL,
                    payload      JSONB        NOT NULL,
                    published_at TIMESTAMPTZ
                )""").update();
    }

    @AfterAll
    static void stopDatabase() {
        POSTGRES.stop();
    }

    @BeforeEach
    void emptyOutbox() {
        jdbc.sql("TRUNCATE TABLE outbox RESTART IDENTITY").update();
    }

    private static void insert(String eventId, String type, String payloadJson) {
        jdbc.sql("INSERT INTO outbox (event_id, type, occurred_at, payload) VALUES (?, ?, ?, ?::jsonb)")
                .params(eventId, type, java.sql.Timestamp.from(Instant.parse("2026-11-28T09:00:00.123456Z")),
                        payloadJson)
                .update();
    }

    private static long pending() {
        return jdbc.sql("SELECT count(*) FROM outbox WHERE published_at IS NULL").query(Long.class).single();
    }

    private OutboxRelay relay(RelayEventsUseCase target, int batchSize) {
        return new OutboxRelay(jdbc, transactionManager, target, Duration.ofMillis(100), batchSize);
    }

    @Test
    @DisplayName("entrega en orden de id, reconstruye el sobre con tipos exactos y marca published_at")
    void deliversInOrderAndMarksPublished() {
        insert("e-1", EventEnvelope.TRADE_EXECUTED,
                "{\"ticker\":\"BKAF\",\"quantity\":4,\"price\":\"100.25\",\"ratio\":0.125,\"ok\":true,"
                        + "\"levels\":[{\"price\":\"99.00\",\"orders\":2}]}");
        insert("e-2", EventEnvelope.BOOK_CHANGED, "{\"ticker\":\"NOVA\"}");

        int marked = relay(collector, 100).relayPending();

        assertThat(marked).isEqualTo(2);
        assertThat(delivered).extracting(EventEnvelope::id).containsExactly("e-1", "e-2");
        EventEnvelope first = delivered.getFirst();
        assertThat(first.type()).isEqualTo(EventEnvelope.TRADE_EXECUTED);
        assertThat(first.occurredAt()).isEqualTo(Instant.parse("2026-11-28T09:00:00.123456Z"));
        assertThat(first.payload()).containsEntry("ticker", "BKAF").containsEntry("quantity", 4L)
                .containsEntry("price", "100.25").containsEntry("ok", true)
                .containsEntry("ratio", new BigDecimal("0.125"))
                .containsEntry("levels", List.of(Map.of("price", "99.00", "orders", 2L)));
        assertThat(pending()).isZero();
        assertThat(relay(collector, 100).relayPending()).isZero();
        assertThat(delivered).hasSize(2);
    }

    @Test
    @DisplayName("cada pasada entrega como mucho un lote")
    void respectsBatchSize() {
        for (int i = 1; i <= 7; i++) {
            insert("e-" + i, EventEnvelope.BOOK_CHANGED, "{\"n\":" + i + "}");
        }
        OutboxRelay relay = relay(collector, 3);

        assertThat(relay.relayPending()).isEqualTo(3);
        assertThat(pending()).isEqualTo(4);
        assertThat(relay.relayPending()).isEqualTo(3);
        assertThat(relay.relayPending()).isEqualTo(1);
        assertThat(delivered).extracting(EventEnvelope::id)
                .containsExactly("e-1", "e-2", "e-3", "e-4", "e-5", "e-6", "e-7");
    }

    @Test
    @DisplayName("FOR UPDATE SKIP LOCKED: se salta las filas que otra transacción tiene bloqueadas")
    void skipsLockedRows() throws Exception {
        insert("e-1", EventEnvelope.BOOK_CHANGED, "{}");
        insert("e-2", EventEnvelope.BOOK_CHANGED, "{}");

        try (var other = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(),
                POSTGRES.getPassword())) {
            other.setAutoCommit(false);
            try (var st = other.createStatement()) {
                st.executeQuery("SELECT id FROM outbox WHERE event_id = 'e-1' FOR UPDATE").close();
            }
            assertThat(relay(collector, 100).relayPending()).isEqualTo(1);
            assertThat(delivered).extracting(EventEnvelope::id).containsExactly("e-2");
            other.rollback();
        }

        assertThat(relay(collector, 100).relayPending()).isEqualTo(1);
        assertThat(delivered).extracting(EventEnvelope::id).containsExactly("e-2", "e-1");
    }

    @Test
    @DisplayName("si relay lanza, confirma lo entregado antes y reintenta el resto en la siguiente pasada")
    void retriesAfterRelayFailure() {
        insert("e-1", EventEnvelope.BOOK_CHANGED, "{}");
        insert("e-2", EventEnvelope.BOOK_CHANGED, "{}");
        insert("e-3", EventEnvelope.BOOK_CHANGED, "{}");
        boolean[] failOnce = {true};
        RelayEventsUseCase flaky = event -> {
            if (event.id().equals("e-2") && failOnce[0]) {
                failOnce[0] = false;
                throw new IllegalStateException("suscriptor caído");
            }
            delivered.add(event);
        };
        OutboxRelay relay = relay(flaky, 100);

        assertThat(relay.relayPending()).isEqualTo(1);
        assertThat(pending()).isEqualTo(2);
        assertThat(relay.relayPending()).isEqualTo(2);
        assertThat(delivered).extracting(EventEnvelope::id).containsExactly("e-1", "e-2", "e-3");
    }

    @Test
    @DisplayName("un payload que no es un objeto JSON se descarta sin bloquear la cola")
    void discardsUnreadableRows() {
        insert("roto", EventEnvelope.BOOK_CHANGED, "[1, 2, 3]");
        insert("e-2", EventEnvelope.BOOK_CHANGED, "{}");

        assertThat(relay(collector, 100).relayPending()).isEqualTo(2);
        assertThat(delivered).extracting(EventEnvelope::id).containsExactly("e-2");
        assertThat(pending()).isZero();
    }

    @Test
    @DisplayName("start sondea en segundo plano y stop lo para")
    void startAndStop() throws Exception {
        CountDownLatch latch = new CountDownLatch(2);
        OutboxRelay relay = relay(event -> {
            delivered.add(event);
            latch.countDown();
        }, 100);
        relay.start();
        relay.start();
        try {
            insert("e-1", EventEnvelope.BOOK_CHANGED, "{}");
            insert("e-2", EventEnvelope.BOOK_CHANGED, "{}");
            assertThat(latch.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(relay.isRunning()).isTrue();
        } finally {
            relay.stop();
            relay.stop();
        }
        assertThat(relay.isRunning()).isFalse();
        insert("e-3", EventEnvelope.BOOK_CHANGED, "{}");
        Thread.sleep(300);
        assertThat(delivered).extracting(EventEnvelope::id).containsExactly("e-1", "e-2");
    }

    @Test
    @DisplayName("la configuración arranca el relay con el contexto y lo para al cerrarlo")
    void configurationManagesLifecycle() {
        OutboxRelay[] captured = new OutboxRelay[1];
        new ApplicationContextRunner()
                .withBean(DataSource.class, () -> dataSource)
                .withBean(PlatformTransactionManager.class, () -> transactionManager)
                .withBean(RelayEventsUseCase.class, () -> collector)
                .withUserConfiguration(OutboxRelayConfiguration.class)
                .withPropertyValues("bookaf.outbox.poll-interval-ms=50", "bookaf.outbox.batch-size=10")
                .run(context -> {
                    OutboxRelay relay = context.getBean(OutboxRelay.class);
                    captured[0] = relay;
                    assertThat(relay.isRunning()).isTrue();
                    insert("e-1", EventEnvelope.BOOK_CHANGED, "{}");
                    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
                    while (delivered.isEmpty() && System.nanoTime() < deadline) {
                        Thread.onSpinWait();
                    }
                    assertThat(delivered).extracting(EventEnvelope::id).containsExactly("e-1");
                });
        assertThat(captured[0].isRunning()).isFalse();
    }
}
