package dev.pedrogomez.bookaf.adapter.in.ws;

import dev.pedrogomez.bookaf.application.port.in.OrderView;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderCommand;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderResult;
import dev.pedrogomez.bookaf.application.port.in.TradeView;
import dev.pedrogomez.bookaf.domain.book.BookSnapshot;
import dev.pedrogomez.bookaf.domain.book.Level;
import dev.pedrogomez.bookaf.domain.order.OrderType;
import dev.pedrogomez.bookaf.domain.order.Side;
import dev.pedrogomez.bookaf.domain.order.TimeInForce;
import dev.pedrogomez.bookaf.domain.shared.AccountId;
import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Quantity;
import dev.pedrogomez.bookaf.domain.shared.Ticker;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Traducción entre los mensajes JSON del WebSocket y la aplicación. Mismos campos y formato que la API REST
 * (importes como string decimal). Los mensajes se manejan como {@code Map} para no atar el protocolo a clases.
 */
final class WsMessages {

    private WsMessages() {
    }

    // ------------------------------------------------------------------ entrada

    static String text(Map<String, Object> message, String field) {
        Object value = message.get(field);
        if (value == null) {
            return null;
        }
        if (value instanceof String s) {
            return s.isBlank() ? null : s.trim();
        }
        if (value instanceof Number || value instanceof Boolean) {
            return value.toString();
        }
        throw new IllegalArgumentException("El campo «" + field + "» debe ser un texto");
    }

    static String required(Map<String, Object> message, String field) {
        String value = text(message, field);
        if (value == null) {
            throw new IllegalArgumentException("Falta el campo «" + field + "»");
        }
        return value;
    }

    static Ticker ticker(Map<String, Object> message) {
        return Ticker.of(required(message, "ticker").toUpperCase(Locale.ROOT));
    }

    /**
     * Mismas reglas que {@code POST /api/orders}: atajos IOC/FOK, TIF opcional y precio como string. Como {@code type}
     * ya es el tipo de mensaje, la orden llega de una de estas dos formas:
     * <ul>
     *   <li>anidada: {@code {"type":"submit","order":{...cuerpo exacto de POST /api/orders...}}};</li>
     *   <li>plana: {@code {"type":"submit", ...mismos campos, con el tipo de orden en "orderType"}}.</li>
     * </ul>
     * {@code idempotencyKey} puede ir en el mensaje o dentro de {@code order}.
     */
    @SuppressWarnings("unchecked")
    static SubmitOrderCommand toCommand(Map<String, Object> envelope) {
        Object nested = envelope.get("order");
        Map<String, Object> message;
        String typeField;
        if (nested instanceof Map<?, ?> map) {
            message = (Map<String, Object>) map;
            typeField = "type";
        } else if (nested == null) {
            message = envelope;
            typeField = "orderType";
        } else {
            throw new IllegalArgumentException("El campo «order» debe ser un objeto");
        }
        String key = text(message, "idempotencyKey");
        if (key == null && message != envelope) {
            key = text(envelope, "idempotencyKey");
        }
        Side side = parseEnum(Side.class, required(message, "side"), "lado", "BUY o SELL");
        String rawType = required(message, typeField).toUpperCase(Locale.ROOT);
        String rawTif = text(message, "tif");
        OrderType type;
        TimeInForce tif;
        if (rawType.equals("IOC") || rawType.equals("FOK")) {
            type = OrderType.LIMIT;
            tif = TimeInForce.valueOf(rawType);
            if (rawTif != null && !rawTif.equalsIgnoreCase(rawType)) {
                throw new IllegalArgumentException("El tipo " + rawType + " ya fija el TIF; no indiques otro");
            }
        } else {
            type = parseEnum(OrderType.class, rawType, "tipo", "LIMIT, MARKET, IOC o FOK");
            tif = rawTif == null ? (type == OrderType.MARKET ? TimeInForce.IOC : TimeInForce.GTC)
                    : parseEnum(TimeInForce.class, rawTif, "TIF", "GTC, IOC o FOK");
        }
        String price = text(message, "price");
        return new SubmitOrderCommand(Optional.ofNullable(key),
                AccountId.of(required(message, "accountId")), ticker(message), side, type, tif,
                Quantity.of(quantity(message.get("quantity"))),
                price == null ? Optional.empty() : Optional.of(Price.of(price)));
    }

    private static long quantity(Object raw) {
        if (raw == null) {
            throw new IllegalArgumentException("Falta el campo «quantity»");
        }
        try {
            BigDecimal value = new BigDecimal(raw.toString().trim());
            long units = value.longValueExact();
            if (units <= 0) {
                throw new IllegalArgumentException("La cantidad debe ser mayor que cero");
            }
            return units;
        } catch (NumberFormatException | ArithmeticException e) {
            throw new IllegalArgumentException("La cantidad debe ser un número entero de títulos: " + raw);
        }
    }

    static <E extends Enum<E>> E parseEnum(Class<E> type, String raw, String field, String allowed) {
        try {
            return Enum.valueOf(type, raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Valor de " + field + " no válido: «" + raw + "» (" + allowed + ")");
        }
    }

    // ------------------------------------------------------------------ salida

    static Map<String, Object> book(BookSnapshot s) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("ticker", s.ticker().symbol());
        snapshot.put("bids", levels(s.bids()));
        snapshot.put("asks", levels(s.asks()));
        snapshot.put("lastPrice", s.lastPrice().map(Price::toString).orElse(null));
        snapshot.put("spread", s.spread().map(Object::toString).orElse(null));
        snapshot.put("status", s.status().name());
        snapshot.put("haltedUntil", s.haltedUntil().map(Object::toString).orElse(null));
        return envelope("book", null, Map.of("snapshot", snapshot));
    }

    /** Mensaje {@code book} a partir del payload de un evento {@code book.changed} (mismas claves, nulos explícitos). */
    static Map<String, Object> bookFromEvent(Map<String, Object> payload) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        for (String key : List.of("ticker", "bids", "asks", "lastPrice", "spread", "status", "haltedUntil")) {
            snapshot.put(key, payload.get(key));
        }
        return envelope("book", null, Map.of("snapshot", snapshot));
    }

    private static List<Map<String, Object>> levels(List<Level> levels) {
        return levels.stream().map(l -> {
            Map<String, Object> level = new LinkedHashMap<>();
            level.put("price", l.price().toString());
            level.put("quantity", l.total().units());
            level.put("orders", l.orders());
            return level;
        }).toList();
    }

    static Map<String, Object> ack(String id, SubmitOrderResult result) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("order", order(result.order()));
        body.put("trades", result.trades().stream().map(WsMessages::trade).toList());
        body.put("replayed", result.replayed());
        body.put("haltTriggered", result.haltTriggered());
        return envelope("ack", id, body);
    }

    static Map<String, Object> subscribed(String id, Ticker ticker) {
        return envelope("subscribed", id, Map.of("ticker", ticker.symbol()));
    }

    static Map<String, Object> unsubscribed(String id, Ticker ticker) {
        return envelope("unsubscribed", id, Map.of("ticker", ticker.symbol()));
    }

    static Map<String, Object> pong(String id) {
        return envelope("pong", id, Map.of());
    }

    static Map<String, Object> error(String id, int status, String code, String title, String detail) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", status);
        body.put("code", code);
        body.put("title", title);
        body.put("detail", detail);
        return envelope("error", id, body);
    }

    static Map<String, Object> order(OrderView o) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", o.id().value());
        m.put("accountId", o.accountId().value());
        m.put("ticker", o.ticker().symbol());
        m.put("side", o.side().name());
        m.put("type", o.type().name());
        m.put("tif", o.tif().name());
        m.put("limitPrice", o.limitPrice().map(Price::toString).orElse(null));
        m.put("quantity", o.original().units());
        m.put("filled", o.filled().units());
        m.put("remaining", o.remaining().units());
        m.put("status", o.status().name());
        m.put("cancelReason", o.cancelReason().map(Enum::name).orElse(null));
        m.put("sequence", o.sequence());
        m.put("acceptedAt", String.valueOf(o.acceptedAt()));
        return m;
    }

    private static Map<String, Object> trade(TradeView t) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", t.id().value());
        m.put("ticker", t.ticker().symbol());
        m.put("price", t.price().toString());
        m.put("quantity", t.quantity().units());
        m.put("notional", t.notional().toString());
        m.put("buyOrderId", t.buyOrderId().value());
        m.put("sellOrderId", t.sellOrderId().value());
        m.put("buyAccount", t.buyAccount().value());
        m.put("sellAccount", t.sellAccount().value());
        m.put("aggressor", t.aggressor().name());
        m.put("executedAt", t.executedAt().toString());
        m.put("sequence", t.sequence());
        return m;
    }

    private static Map<String, Object> envelope(String type, String id, Map<String, Object> body) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("type", type);
        if (id != null) {
            m.put("id", id);
        }
        m.putAll(body);
        return m;
    }
}
