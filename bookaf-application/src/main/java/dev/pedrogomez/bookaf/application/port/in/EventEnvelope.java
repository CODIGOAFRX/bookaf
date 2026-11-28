package dev.pedrogomez.bookaf.application.port.in;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Sobre de evento neutro respecto al transporte. El {@code payload} solo admite {@code String}, {@code Number},
 * {@code Boolean}, {@code List} y {@code Map} (sin nulos); los importes van como string decimal.
 */
public record EventEnvelope(String id, String type, Instant occurredAt, Map<String, Object> payload) {

    public static final String ORDER_ACCEPTED = "order.accepted";
    public static final String ORDER_REJECTED = "order.rejected";
    public static final String ORDER_CANCELLED = "order.cancelled";
    public static final String TRADE_EXECUTED = "trade.executed";
    public static final String MARKET_HALTED = "market.halted";
    public static final String MARKET_RESUMED = "market.resumed";
    public static final String LEDGER_POSTED = "ledger.posted";
    public static final String BOOK_CHANGED = "book.changed";
    public static final String PORT_TOUCHED = "port.touched";
    public static final String TRACE_COMPLETED = "trace.completed";
    public static final String CHAOS_APPLIED = "chaos.applied";
    public static final String DEMO_RESET = "demo.reset";

    public EventEnvelope {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(occurredAt, "occurredAt");
        Objects.requireNonNull(payload, "payload");
        payload.forEach((key, value) -> requireAllowed(key, value));
        payload = Collections.unmodifiableMap(new LinkedHashMap<>(payload));
    }

    private static void requireAllowed(Object key, Object value) {
        if (value instanceof String || value instanceof Number || value instanceof Boolean) {
            return;
        }
        if (value instanceof List<?> list) {
            list.forEach(item -> requireAllowed(key, item));
            return;
        }
        if (value instanceof Map<?, ?> map) {
            map.forEach((k, v) -> {
                if (!(k instanceof String)) {
                    throw new IllegalArgumentException("Las claves del payload deben ser String (" + key + ")");
                }
                requireAllowed(k, v);
            });
            return;
        }
        throw new IllegalArgumentException("Valor no admitido en el payload (" + key + "): "
                + (value == null ? "null" : value.getClass().getName()));
    }
}
