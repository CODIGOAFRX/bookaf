package dev.pedrogomez.bookaf.adapter.out.outbox;

import dev.pedrogomez.bookaf.application.port.in.EventEnvelope;
import dev.pedrogomez.bookaf.application.port.in.RelayEventsUseCase;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Relay del outbox transaccional: cada {@code pollInterval} (100 ms por defecto) lee en una transacción hasta
 * {@code batchSize} eventos pendientes con {@code FOR UPDATE SKIP LOCKED} (varias instancias no se pisan), los entrega
 * en orden a {@link RelayEventsUseCase#relay} y marca {@code published_at}. La entrega es <em>al menos una vez</em>:
 * si el proceso cae entre la entrega y el commit, el lote se repite.
 *
 * <p><b>Contrato de tabla</b> (lo crea la migración de {@code bookaf-adapter-out-persistence-jpa}; este módulo no
 * depende de él, solo comparte los nombres):
 * <pre>
 * outbox (
 *   id           BIGSERIAL PRIMARY KEY,   -- orden de entrega
 *   event_id     VARCHAR   NOT NULL,      -- EventEnvelope.id
 *   type         VARCHAR   NOT NULL,      -- EventEnvelope.type
 *   occurred_at  TIMESTAMPTZ NOT NULL,    -- EventEnvelope.occurredAt
 *   payload      JSONB     NOT NULL,      -- EventEnvelope.payload como objeto JSON
 *   published_at TIMESTAMPTZ NULL         -- NULL = pendiente
 * )
 * </pre>
 *
 * <p>Errores: una fila cuyo JSON no se puede convertir en {@link EventEnvelope} se marca como publicada y se registra
 * (no puede bloquear la cola para siempre). Si {@code relay} lanza, se confirman las entregadas antes y el resto del
 * lote se reintenta en la siguiente pasada.
 */
public final class OutboxRelay {

    public static final Duration DEFAULT_POLL_INTERVAL = Duration.ofMillis(100);
    public static final int DEFAULT_BATCH_SIZE = 100;

    private static final Log log = LogFactory.getLog(OutboxRelay.class);
    private static final TypeReference<Map<String, Object>> PAYLOAD = new TypeReference<>() {
    };

    private static final String SELECT_PENDING = """
            SELECT id, event_id, type, occurred_at, payload::text AS payload
            FROM outbox
            WHERE published_at IS NULL
            ORDER BY id
            LIMIT :limit
            FOR UPDATE SKIP LOCKED""";
    private static final String MARK_PUBLISHED = "UPDATE outbox SET published_at = now() WHERE id IN (:ids)";

    private record Row(long id, String eventId, String type, OffsetDateTime occurredAt, String payload) {
    }

    private final JdbcClient jdbc;
    private final TransactionTemplate tx;
    private final RelayEventsUseCase relay;
    private final Duration pollInterval;
    private final int batchSize;
    /** Los enteros como {@code Long} y los decimales como {@code BigDecimal}: nunca {@code double}. */
    private final JsonMapper mapper = JsonMapper.builder()
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .enable(DeserializationFeature.USE_LONG_FOR_INTS)
            .build();

    private ScheduledExecutorService scheduler;

    public OutboxRelay(JdbcClient jdbc, PlatformTransactionManager transactionManager, RelayEventsUseCase relay) {
        this(jdbc, transactionManager, relay, DEFAULT_POLL_INTERVAL, DEFAULT_BATCH_SIZE);
    }

    public OutboxRelay(JdbcClient jdbc, PlatformTransactionManager transactionManager, RelayEventsUseCase relay,
                       Duration pollInterval, int batchSize) {
        this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
        this.tx = new TransactionTemplate(Objects.requireNonNull(transactionManager, "transactionManager"));
        this.relay = Objects.requireNonNull(relay, "relay");
        this.pollInterval = Objects.requireNonNull(pollInterval, "pollInterval");
        if (pollInterval.isNegative() || pollInterval.isZero()) {
            throw new IllegalArgumentException("El intervalo de sondeo debe ser positivo");
        }
        if (batchSize < 1) {
            throw new IllegalArgumentException("El tamaño de lote debe ser al menos 1");
        }
        this.batchSize = batchSize;
    }

    /** Arranca el sondeo periódico en un hilo propio. Idempotente. */
    public synchronized void start() {
        if (scheduler != null) {
            return;
        }
        scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "bookaf-outbox-relay");
            thread.setDaemon(true);
            return thread;
        });
        long millis = pollInterval.toMillis();
        scheduler.scheduleWithFixedDelay(this::tick, millis, millis, TimeUnit.MILLISECONDS);
    }

    /** Para el sondeo y espera a que termine la pasada en curso. Idempotente. */
    public synchronized void stop() {
        if (scheduler == null) {
            return;
        }
        scheduler.shutdown();
        try {
            if (!scheduler.awaitTermination(5, TimeUnit.SECONDS)) {
                scheduler.shutdownNow();
            }
        } catch (InterruptedException e) {
            scheduler.shutdownNow();
            Thread.currentThread().interrupt();
        } finally {
            scheduler = null;
        }
    }

    public synchronized boolean isRunning() {
        return scheduler != null;
    }

    /** Una pasada: entrega un lote y devuelve cuántas filas ha marcado como publicadas. */
    public int relayPending() {
        Integer marked = tx.execute(status -> {
            List<Row> rows = jdbc.sql(SELECT_PENDING)
                    .param("limit", batchSize)
                    .query((rs, n) -> new Row(rs.getLong("id"), rs.getString("event_id"), rs.getString("type"),
                            rs.getObject("occurred_at", OffsetDateTime.class), rs.getString("payload")))
                    .list();
            List<Long> done = new ArrayList<>(rows.size());
            for (Row row : rows) {
                EventEnvelope event;
                try {
                    event = toEnvelope(row);
                } catch (RuntimeException e) {
                    log.error("Evento del outbox " + row.id() + " ilegible; se descarta", e);
                    done.add(row.id());
                    continue;
                }
                try {
                    relay.relay(event);
                } catch (RuntimeException e) {
                    log.warn("Fallo al entregar el evento del outbox " + row.id() + "; se reintentará", e);
                    break;
                }
                done.add(row.id());
            }
            if (!done.isEmpty()) {
                jdbc.sql(MARK_PUBLISHED).param("ids", done).update();
            }
            return done.size();
        });
        return marked == null ? 0 : marked;
    }

    private EventEnvelope toEnvelope(Row row) {
        Map<String, Object> payload = mapper.readValue(row.payload(), PAYLOAD);
        return new EventEnvelope(row.eventId(), row.type(), row.occurredAt().toInstant(), payload);
    }

    private void tick() {
        try {
            // Si el lote venía lleno puede haber más: se sigue sin esperar al siguiente intervalo.
            while (relayPending() >= batchSize) {
                if (Thread.currentThread().isInterrupted()) {
                    return;
                }
            }
        } catch (RuntimeException e) {
            // Nunca dejar que una excepción cancele la tarea periódica.
            log.warn("Pasada del relay del outbox fallida", e);
        }
    }
}
