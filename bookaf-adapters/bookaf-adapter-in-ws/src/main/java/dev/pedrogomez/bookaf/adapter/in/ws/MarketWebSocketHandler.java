package dev.pedrogomez.bookaf.adapter.in.ws;

import dev.pedrogomez.bookaf.application.port.in.EventEnvelope;
import dev.pedrogomez.bookaf.application.port.in.GetOrderBookUseCase;
import dev.pedrogomez.bookaf.application.port.in.IdempotencyConflictException;
import dev.pedrogomez.bookaf.application.port.in.NotOrderOwnerException;
import dev.pedrogomez.bookaf.application.port.in.OrderRejectedException;
import dev.pedrogomez.bookaf.application.port.in.StreamEventsUseCase;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderUseCase;
import dev.pedrogomez.bookaf.application.port.in.Subscription;
import dev.pedrogomez.bookaf.application.port.in.AccountNotFoundException;
import dev.pedrogomez.bookaf.domain.book.MarketHaltedException;
import dev.pedrogomez.bookaf.domain.book.UnknownTickerException;
import dev.pedrogomez.bookaf.domain.order.InvalidOrderException;
import dev.pedrogomez.bookaf.domain.order.OrderNotFoundException;
import dev.pedrogomez.bookaf.domain.shared.DomainException;
import dev.pedrogomez.bookaf.domain.shared.Ticker;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;

/**
 * {@code /ws/market}: protocolo JSON (§5).
 * <ul>
 *   <li>{@code {"type":"subscribe","ticker":"BKAF"}} → {@code subscribed} + {@code book} inmediato y un {@code book}
 *       en cada {@code book.changed} del ticker. {@code unsubscribe} deja de enviarlo.</li>
 *   <li>{@code {"type":"submit", ...mismos campos que POST /api/orders, "idempotencyKey"?}} → {@code ack} con la
 *       orden y sus trades, o {@code error} con {@code status}, {@code code}, {@code title} y {@code detail}.</li>
 *   <li>{@code {"type":"ping"}} → {@code pong}. El campo opcional {@code id} se devuelve en la respuesta.</li>
 * </ul>
 * Cada sesión tiene una cola de salida que vacía un hilo virtual propio: el motor nunca espera a un cliente lento.
 * Si la cola se llena, la sesión se cierra.
 */
public class MarketWebSocketHandler extends TextWebSocketHandler implements AutoCloseable {

    static final int OUTBOX_CAPACITY = 2_048;
    static final int MAX_TICKERS_PER_SESSION = 16;
    private static final int SNAPSHOT_DEPTH = 10;
    private static final System.Logger LOG = System.getLogger(MarketWebSocketHandler.class.getName());
    private static final TypeReference<Map<String, Object>> MESSAGE = new TypeReference<>() {
    };
    private static final ThreadLocal<String> CURRENT_MESSAGE_ID = new ThreadLocal<>();

    private final SubmitOrderUseCase submit;
    private final GetOrderBookUseCase books;
    private final JsonMapper json = JsonMapper.builder().build();
    private final Map<String, Client> clients = new ConcurrentHashMap<>();
    private final Subscription subscription;

    /** Estado de una conexión. */
    private final class Client {
        private final WebSocketSession session;
        private final Set<Ticker> tickers = ConcurrentHashMap.newKeySet();
        private final BlockingQueue<String> outbox = new ArrayBlockingQueue<>(OUTBOX_CAPACITY);
        private final Thread sender;
        private volatile boolean open = true;

        private Client(WebSocketSession session) {
            this.session = session;
            this.sender = Thread.ofVirtual().name("bookaf-ws-" + session.getId()).unstarted(this::pump);
        }

        void send(Map<String, Object> message) {
            if (!open) {
                return;
            }
            if (!outbox.offer(json.writeValueAsString(message))) {
                LOG.log(System.Logger.Level.INFO, "Cliente WebSocket demasiado lento, se cierra " + session.getId());
                shutdown(CloseStatus.SESSION_NOT_RELIABLE);
            }
        }

        private void pump() {
            try {
                while (open) {
                    String message = outbox.take();
                    session.sendMessage(new TextMessage(message));
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (IOException | IllegalStateException e) {
                shutdown(CloseStatus.SERVER_ERROR);
            }
        }

        void shutdown(CloseStatus status) {
            if (!open) {
                return;
            }
            open = false;
            clients.remove(session.getId());
            sender.interrupt();
            try {
                if (session.isOpen()) {
                    session.close(status);
                }
            } catch (IOException e) {
                // La conexión ya se había cerrado.
            }
        }
    }

    public MarketWebSocketHandler(SubmitOrderUseCase submit, GetOrderBookUseCase books, StreamEventsUseCase events) {
        this.submit = Objects.requireNonNull(submit, "submit");
        this.books = Objects.requireNonNull(books, "books");
        this.subscription = Objects.requireNonNull(events, "events").subscribe(this::onEvent);
    }

    /**
     * Id del mensaje WebSocket que se está procesando en este hilo (el {@code id} del cliente o uno generado). Bootstrap
     * lo puede usar como {@code traceId}.
     */
    public static Optional<String> currentMessageId() {
        return Optional.ofNullable(CURRENT_MESSAGE_ID.get());
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        Client client = new Client(session);
        clients.put(session.getId(), client);
        client.sender.start();
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        Client client = clients.remove(session.getId());
        if (client != null) {
            client.shutdown(status);
        }
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        afterConnectionClosed(session, CloseStatus.SERVER_ERROR);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage textMessage) {
        Client client = clients.get(session.getId());
        if (client == null) {
            return;
        }
        Map<String, Object> message;
        try {
            message = json.readValue(textMessage.getPayload(), MESSAGE);
        } catch (JacksonException e) {
            client.send(WsMessages.error(null, 400, "VALIDATION_ERROR", "Mensaje no válido",
                    "El mensaje debe ser un objeto JSON"));
            return;
        }
        String id = safeId(message);
        CURRENT_MESSAGE_ID.set(id == null ? UUID.randomUUID().toString() : id);
        try {
            client.send(handle(client, id, message));
        } catch (RuntimeException e) {
            client.send(errorFor(id, e));
        } finally {
            CURRENT_MESSAGE_ID.remove();
        }
    }

    private Map<String, Object> handle(Client client, String id, Map<String, Object> message) {
        String type = WsMessages.required(message, "type");
        switch (type) {
            case "subscribe" -> {
                Ticker ticker = WsMessages.ticker(message);
                if (!client.tickers.contains(ticker) && client.tickers.size() >= MAX_TICKERS_PER_SESSION) {
                    throw new IllegalArgumentException("Como mucho " + MAX_TICKERS_PER_SESSION + " tickers por conexión");
                }
                // Primero se apunta y luego se toma la foto: si entra un book.changed entre medias, la foto que se
                // envía después es igual o más reciente, así que el cliente nunca se queda con un libro viejo.
                boolean added = client.tickers.add(ticker);
                Map<String, Object> snapshot;
                try {
                    snapshot = WsMessages.book(books.snapshot(ticker, SNAPSHOT_DEPTH));
                } catch (RuntimeException e) {
                    if (added) {
                        client.tickers.remove(ticker);
                    }
                    throw e;
                }
                client.send(WsMessages.subscribed(id, ticker));
                return snapshot;
            }
            case "unsubscribe" -> {
                Ticker ticker = WsMessages.ticker(message);
                client.tickers.remove(ticker);
                return WsMessages.unsubscribed(id, ticker);
            }
            case "submit" -> {
                return WsMessages.ack(id, submit.submit(WsMessages.toCommand(message)));
            }
            case "ping" -> {
                return WsMessages.pong(id);
            }
            default -> throw new IllegalArgumentException(
                    "Tipo de mensaje desconocido: «" + type + "» (subscribe, unsubscribe, submit o ping)");
        }
    }

    private static String safeId(Map<String, Object> message) {
        try {
            String id = WsMessages.text(message, "id");
            return id != null && id.length() <= 128 ? id : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Mismo mapeo de estados y códigos que la API REST. */
    static Map<String, Object> errorFor(String id, RuntimeException e) {
        return switch (e) {
            case OrderRejectedException r ->
                    WsMessages.error(id, 422, r.code(), "Orden rechazada por el riesgo pre-trade", r.detail());
            case IdempotencyConflictException c ->
                    WsMessages.error(id, 422, c.code(), "Idempotency-Key reutilizada con otra orden", c.getMessage());
            case MarketHaltedException h -> WsMessages.error(id, 409, h.code(), "Mercado detenido", h.getMessage());
            case OrderNotFoundException n -> WsMessages.error(id, 404, n.code(), "Recurso no encontrado", n.getMessage());
            case AccountNotFoundException n -> WsMessages.error(id, 404, n.code(), "Recurso no encontrado", n.getMessage());
            case UnknownTickerException n -> WsMessages.error(id, 404, n.code(), "Recurso no encontrado", n.getMessage());
            case NotOrderOwnerException o ->
                    WsMessages.error(id, 403, o.code(), "La orden no pertenece a esta cuenta", o.getMessage());
            case InvalidOrderException i -> WsMessages.error(id, 400, i.code(), "Orden no válida", i.getMessage());
            case DomainException d -> WsMessages.error(id, 422, d.code(), "Operación no permitida", d.getMessage());
            case IllegalArgumentException a ->
                    WsMessages.error(id, 400, "VALIDATION_ERROR", "Mensaje no válido", a.getMessage());
            default -> {
                LOG.log(System.Logger.Level.ERROR, "Error no controlado en el WebSocket", e);
                yield WsMessages.error(id, 500, "INTERNAL_ERROR", "Error interno",
                        "Algo ha fallado en el servidor. Prueba de nuevo en unos segundos.");
            }
        };
    }

    private void onEvent(EventEnvelope event) {
        if (!EventEnvelope.BOOK_CHANGED.equals(event.type()) || clients.isEmpty()) {
            return;
        }
        Object symbol = event.payload().get("ticker");
        if (!(symbol instanceof String s)) {
            return;
        }
        Ticker ticker = Ticker.of(s);
        Map<String, Object> message = null;
        for (Client client : clients.values()) {
            if (client.tickers.contains(ticker)) {
                if (message == null) {
                    message = WsMessages.bookFromEvent(event.payload());
                }
                client.send(message);
            }
        }
    }

    /** Conexiones abiertas (diagnóstico y tests). */
    public int openSessions() {
        return clients.size();
    }

    @Override
    public void close() {
        subscription.close();
        clients.values().forEach(client -> client.shutdown(CloseStatus.GOING_AWAY));
    }
}
