package dev.pedrogomez.bookaf.adapter.in.ws;

import dev.pedrogomez.bookaf.application.port.in.EventEnvelope;
import dev.pedrogomez.bookaf.application.port.in.GetOrderBookUseCase;
import dev.pedrogomez.bookaf.application.port.in.OrderRejectedException;
import dev.pedrogomez.bookaf.application.port.in.OrderView;
import dev.pedrogomez.bookaf.application.port.in.StreamEventsUseCase;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderCommand;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderResult;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderUseCase;
import dev.pedrogomez.bookaf.application.port.in.Subscription;
import dev.pedrogomez.bookaf.domain.book.BookSnapshot;
import dev.pedrogomez.bookaf.domain.book.Level;
import dev.pedrogomez.bookaf.domain.breaker.MarketStatus;
import dev.pedrogomez.bookaf.domain.order.Order;
import dev.pedrogomez.bookaf.domain.order.OrderType;
import dev.pedrogomez.bookaf.domain.order.Side;
import dev.pedrogomez.bookaf.domain.order.TimeInForce;
import dev.pedrogomez.bookaf.domain.risk.RiskRejection;
import dev.pedrogomez.bookaf.domain.shared.AccountId;
import dev.pedrogomez.bookaf.domain.shared.OrderId;
import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Quantity;
import dev.pedrogomez.bookaf.domain.shared.Ticker;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketMessage;
import org.springframework.web.socket.WebSocketSession;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MarketWebSocketHandlerTest {

    private static final Ticker BKAF = Ticker.of("BKAF");
    private static final Instant T0 = Instant.parse("2026-11-28T09:00:00Z");
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final SubmitOrderUseCase submit = mock(SubmitOrderUseCase.class);
    private final GetOrderBookUseCase books = mock(GetOrderBookUseCase.class);
    private final StreamEventsUseCase events = mock(StreamEventsUseCase.class);
    private final BlockingQueue<Map<String, Object>> sent = new LinkedBlockingQueue<>();
    private MarketWebSocketHandler handler;
    private WebSocketSession session;
    private Consumer<EventEnvelope> subscriber;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() throws Exception {
        ArgumentCaptor<Consumer<EventEnvelope>> captor = ArgumentCaptor.forClass(Consumer.class);
        when(events.subscribe(captor.capture())).thenReturn(mock(Subscription.class));
        handler = new MarketWebSocketHandler(submit, books, events);
        subscriber = captor.getValue();

        session = mock(WebSocketSession.class);
        when(session.getId()).thenReturn("s-1");
        when(session.isOpen()).thenReturn(true);
        doAnswer(invocation -> {
            WebSocketMessage<?> message = invocation.getArgument(0);
            sent.add(JSON.readValue((String) message.getPayload(), new TypeReference<Map<String, Object>>() {
            }));
            return null;
        }).when(session).sendMessage(any());
        handler.afterConnectionEstablished(session);
    }

    @AfterEach
    void tearDown() {
        handler.close();
    }

    private Map<String, Object> next() throws InterruptedException {
        Map<String, Object> message = sent.poll(5, TimeUnit.SECONDS);
        assertThat(message).as("mensaje del servidor").isNotNull();
        return message;
    }

    private void receive(String json) throws Exception {
        handler.handleMessage(session, new TextMessage(json));
    }

    private static BookSnapshot snapshot() {
        return new BookSnapshot(BKAF, List.of(new Level(Price.of("99.95"), Quantity.of(10), 2)),
                List.of(new Level(Price.of("100.05"), Quantity.of(10), 2)), Optional.of(Price.of("100.00")),
                Optional.empty(), MarketStatus.OPEN, Optional.empty());
    }

    private static OrderView order() {
        return OrderView.from(Order.limit(OrderId.next(7), AccountId.of("DEMO-1"), BKAF, Side.BUY, Price.of("100.05"),
                Quantity.of(10), TimeInForce.GTC, 7, T0));
    }

    @Test
    @DisplayName("subscribe envía la foto al momento y otra en cada book.changed del ticker")
    @SuppressWarnings("unchecked")
    void subscribeAndUpdates() throws Exception {
        when(books.snapshot(BKAF, 10)).thenReturn(snapshot());
        receive("{\"type\":\"subscribe\",\"ticker\":\"bkaf\",\"id\":\"m-1\"}");

        Map<String, Object> subscribed = next();
        assertThat(subscribed).containsEntry("type", "subscribed").containsEntry("id", "m-1")
                .containsEntry("ticker", "BKAF");
        Map<String, Object> book = next();
        assertThat(book).containsEntry("type", "book");
        Map<String, Object> snapshot = (Map<String, Object>) book.get("snapshot");
        assertThat(snapshot).containsEntry("lastPrice", "100.00").containsEntry("status", "OPEN");
        assertThat((List<Map<String, Object>>) snapshot.get("bids")).first()
                .satisfies(level -> assertThat(level).containsEntry("price", "99.95"));

        subscriber.accept(new EventEnvelope("e-1", EventEnvelope.BOOK_CHANGED, T0,
                Map.of("ticker", "NOVA", "bids", List.of(), "asks", List.of(), "status", "OPEN")));
        subscriber.accept(new EventEnvelope("e-2", EventEnvelope.BOOK_CHANGED, T0,
                Map.of("ticker", "BKAF", "bids", List.of(), "asks", List.of(), "status", "HALTED",
                        "haltedUntil", "2026-11-28T09:00:15Z")));
        Map<String, Object> update = next();
        assertThat((Map<String, Object>) update.get("snapshot"))
                .containsEntry("ticker", "BKAF").containsEntry("status", "HALTED").containsEntry("lastPrice", null);
        assertThat(sent.poll(200, TimeUnit.MILLISECONDS)).as("NOVA no está suscrito").isNull();
    }

    @Test
    @DisplayName("submit con la orden anidada usa el cuerpo exacto de REST, atajo FOK incluido")
    void submitNestedOrder() throws Exception {
        when(submit.submit(any())).thenReturn(new SubmitOrderResult(order(), List.of(), false, false));
        receive("""
                {"type":"submit","id":"m-2","idempotencyKey":"k-1","order":{"accountId":"DEMO-1","ticker":"BKAF",
                 "side":"BUY","type":"FOK","quantity":10,"price":"100.05"}}
                """);
        assertThat(next()).containsEntry("type", "ack").containsEntry("id", "m-2");
        ArgumentCaptor<SubmitOrderCommand> command = ArgumentCaptor.forClass(SubmitOrderCommand.class);
        verify(submit).submit(command.capture());
        assertThat(command.getValue().type()).isEqualTo(OrderType.LIMIT);
        assertThat(command.getValue().tif()).isEqualTo(TimeInForce.FOK);
        assertThat(command.getValue().idempotencyKey()).contains("k-1");
        assertThat(command.getValue().limitPrice()).contains(Price.of("100.05"));
    }

    @Test
    @DisplayName("submit plano sin orderType → error 400 que nombra el campo")
    void submitFlatWithoutOrderType() throws Exception {
        receive("""
                {"type":"submit","id":"m-3","accountId":"DEMO-1","ticker":"BKAF","side":"BUY","quantity":10}
                """);
        assertThat(next()).containsEntry("type", "error").containsEntry("status", 400)
                .containsEntry("detail", "Falta el campo «orderType»");
    }

    @Test
    @DisplayName("submit válido → ack; rechazo de riesgo → error 422 con el código del motivo")
    @SuppressWarnings("unchecked")
    void submitAckAndRiskError() throws Exception {
        when(submit.submit(any())).thenReturn(new SubmitOrderResult(order(), List.of(), false, false));
        handler.handleMessage(session, new TextMessage(submitJson("m-4")));
        Map<String, Object> ack = next();
        assertThat(ack).containsEntry("type", "ack").containsEntry("id", "m-4").containsEntry("replayed", false);
        assertThat((Map<String, Object>) ack.get("order")).containsEntry("id", "O-7").containsEntry("limitPrice", "100.05");

        ArgumentCaptor<SubmitOrderCommand> command = ArgumentCaptor.forClass(SubmitOrderCommand.class);
        verify(submit).submit(command.capture());
        assertThat(command.getValue().type()).isEqualTo(OrderType.LIMIT);
        assertThat(command.getValue().idempotencyKey()).contains("k-9");

        when(submit.submit(any())).thenThrow(new OrderRejectedException(RiskRejection.INSUFFICIENT_BUYING_POWER,
                "Saldo insuficiente", order()));
        handler.handleMessage(session, new TextMessage(submitJson("m-5")));
        Map<String, Object> error = next();
        assertThat(error).containsEntry("type", "error").containsEntry("id", "m-5").containsEntry("status", 422)
                .containsEntry("code", "INSUFFICIENT_BUYING_POWER").containsEntry("detail", "Saldo insuficiente");
    }

    private static String submitJson(String id) {
        // El protocolo usa "type" para el tipo de mensaje, así que el tipo de orden va en "orderType".
        return "{\"type\":\"submit\",\"id\":\"" + id + "\",\"accountId\":\"DEMO-1\",\"ticker\":\"BKAF\","
                + "\"side\":\"BUY\",\"orderType\":\"LIMIT\",\"quantity\":10,\"price\":\"100.05\","
                + "\"idempotencyKey\":\"k-9\"}";
    }

    @Test
    @DisplayName("JSON roto o tipo desconocido → error 400 en español")
    void invalidMessages() throws Exception {
        receive("{roto");
        assertThat(next()).containsEntry("type", "error").containsEntry("status", 400)
                .containsEntry("detail", "El mensaje debe ser un objeto JSON");
        receive("{\"type\":\"bailar\"}");
        assertThat(next()).containsEntry("code", "VALIDATION_ERROR");
        receive("{\"type\":\"ping\",\"id\":\"p\"}");
        assertThat(next()).containsEntry("type", "pong").containsEntry("id", "p");
    }
}
