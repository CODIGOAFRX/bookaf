package dev.pedrogomez.bookaf.adapter.in.rest;

import dev.pedrogomez.bookaf.application.port.in.CancelOrderUseCase;
import dev.pedrogomez.bookaf.application.port.in.GetLedgerAuditUseCase;
import dev.pedrogomez.bookaf.application.port.in.GetOrderBookUseCase;
import dev.pedrogomez.bookaf.application.port.in.IdempotencyConflictException;
import dev.pedrogomez.bookaf.application.port.in.ManageChaosUseCase;
import dev.pedrogomez.bookaf.application.port.in.NotOrderOwnerException;
import dev.pedrogomez.bookaf.application.port.in.OrderRejectedException;
import dev.pedrogomez.bookaf.application.port.in.OrderView;
import dev.pedrogomez.bookaf.application.port.in.StreamEventsUseCase;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderCommand;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderResult;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderUseCase;
import dev.pedrogomez.bookaf.application.port.in.TradeView;
import dev.pedrogomez.bookaf.domain.book.BookSnapshot;
import dev.pedrogomez.bookaf.domain.book.Level;
import dev.pedrogomez.bookaf.domain.book.MarketHaltedException;
import dev.pedrogomez.bookaf.domain.breaker.MarketStatus;
import dev.pedrogomez.bookaf.domain.order.Order;
import dev.pedrogomez.bookaf.domain.order.OrderNotFoundException;
import dev.pedrogomez.bookaf.domain.order.OrderType;
import dev.pedrogomez.bookaf.domain.order.Side;
import dev.pedrogomez.bookaf.domain.order.TimeInForce;
import dev.pedrogomez.bookaf.domain.book.Trade;
import dev.pedrogomez.bookaf.domain.risk.RiskRejection;
import dev.pedrogomez.bookaf.domain.shared.AccountId;
import dev.pedrogomez.bookaf.domain.shared.Money;
import dev.pedrogomez.bookaf.domain.shared.OrderId;
import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Quantity;
import dev.pedrogomez.bookaf.domain.shared.Ticker;
import dev.pedrogomez.bookaf.domain.shared.TradeId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.matchesPattern;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest
class RestAdapterTest {

    private static final Instant T0 = Instant.parse("2026-11-28T09:00:00Z");
    private static final Ticker BKAF = Ticker.of("BKAF");
    private static final AccountId USER = AccountId.of("DEMO-1");

    private static final String LIMIT_BUY = """
            {"accountId":"DEMO-1","ticker":"BKAF","side":"BUY","type":"LIMIT","quantity":10,"price":"100.05"}
            """;

    @Autowired
    MockMvc mvc;

    @MockitoBean
    SubmitOrderUseCase submit;
    @MockitoBean
    CancelOrderUseCase cancel;
    @MockitoBean
    GetOrderBookUseCase books;
    @MockitoBean
    GetLedgerAuditUseCase audit;
    @MockitoBean
    ManageChaosUseCase chaos;
    @MockitoBean
    StreamEventsUseCase events;

    private static OrderView order(long seq, long filled) {
        Order order = Order.limit(OrderId.next(seq), USER, BKAF, Side.BUY, Price.of("100.05"), Quantity.of(10),
                TimeInForce.GTC, seq, T0);
        if (filled > 0) {
            order.fill(Quantity.of(filled));
        }
        return OrderView.from(order);
    }

    private static SubmitOrderResult result(boolean replayed) {
        Trade trade = new Trade(TradeId.next(1), BKAF, Price.of("100.05"), Quantity.of(4), OrderId.next(1),
                OrderId.next(9), USER, AccountId.of("MM-1"), Side.BUY, T0, 1);
        return new SubmitOrderResult(order(1, 4), List.of(TradeView.from(trade)), replayed, false);
    }

    @Test
    @DisplayName("POST /api/orders nueva → 201, Location, importes como string y la clave llega al caso de uso")
    void submitCreated() throws Exception {
        when(submit.submit(any())).thenReturn(result(false));

        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", "clave-1").content(LIMIT_BUY))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/orders/O-1"))
                .andExpect(header().doesNotExist("Idempotent-Replayed"))
                .andExpect(jsonPath("$.order.id").value("O-1"))
                .andExpect(jsonPath("$.order.limitPrice").value("100.05"))
                .andExpect(jsonPath("$.order.filled").value(4))
                .andExpect(jsonPath("$.trades[0].price").value("100.05"))
                .andExpect(jsonPath("$.trades[0].notional").value("400.20"))
                .andExpect(jsonPath("$.replayed").value(false));

        ArgumentCaptor<SubmitOrderCommand> captor = ArgumentCaptor.forClass(SubmitOrderCommand.class);
        verify(submit).submit(captor.capture());
        SubmitOrderCommand command = captor.getValue();
        assertThat(command.idempotencyKey()).contains("clave-1");
        assertThat(command.type()).isEqualTo(OrderType.LIMIT);
        assertThat(command.tif()).isEqualTo(TimeInForce.GTC);
        assertThat(command.limitPrice()).contains(Price.of("100.05"));
        assertThat(command.quantity()).isEqualTo(Quantity.of(10));
    }

    @Test
    @DisplayName("POST /api/orders repetida → 200 con Idempotent-Replayed: true")
    void submitReplayed() throws Exception {
        when(submit.submit(any())).thenReturn(result(true));

        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", "clave-1").content(LIMIT_BUY))
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(jsonPath("$.replayed").value(true));
    }

    @Test
    @DisplayName("los atajos de la UI: type IOC = LIMIT+IOC y MARKET sin tif = MARKET+IOC")
    void uiShortcuts() throws Exception {
        when(submit.submit(any())).thenReturn(result(false));
        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content("""
                        {"accountId":"DEMO-1","ticker":"bkaf","side":"sell","type":"IOC","quantity":3,"price":"99.00"}
                        """))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content("""
                        {"accountId":"DEMO-1","ticker":"BKAF","side":"BUY","type":"MARKET","quantity":3}
                        """))
                .andExpect(status().isCreated());
        ArgumentCaptor<SubmitOrderCommand> captor = ArgumentCaptor.forClass(SubmitOrderCommand.class);
        verify(submit, org.mockito.Mockito.times(2)).submit(captor.capture());
        assertThat(captor.getAllValues().get(0).type()).isEqualTo(OrderType.LIMIT);
        assertThat(captor.getAllValues().get(0).tif()).isEqualTo(TimeInForce.IOC);
        assertThat(captor.getAllValues().get(0).side()).isEqualTo(Side.SELL);
        assertThat(captor.getAllValues().get(1).type()).isEqualTo(OrderType.MARKET);
        assertThat(captor.getAllValues().get(1).tif()).isEqualTo(TimeInForce.IOC);
    }

    @Test
    @DisplayName("rechazo de riesgo → 422 ProblemDetail con type, code, requestId y la orden rechazada")
    void riskRejectionIs422() throws Exception {
        when(submit.submit(any())).thenThrow(new OrderRejectedException(RiskRejection.FAT_FINGER,
                "El precio se desvía más de un 5 % de la referencia", order(2, 0)));

        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON)
                        .header("X-Request-Id", "req-422").content(LIMIT_BUY))
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(header().string("X-Request-Id", "req-422"))
                .andExpect(jsonPath("$.type").value("urn:bookaf:problem:fat-finger"))
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.title").value("Orden rechazada por el riesgo pre-trade"))
                .andExpect(jsonPath("$.detail").value("El precio se desvía más de un 5 % de la referencia"))
                .andExpect(jsonPath("$.instance").value("/api/orders"))
                .andExpect(jsonPath("$.code").value("FAT_FINGER"))
                .andExpect(jsonPath("$.requestId").value("req-422"))
                .andExpect(jsonPath("$.order.id").value("O-2"));
    }

    @Test
    @DisplayName("Idempotency-Key con otra orden → 422 idempotency-conflict")
    void idempotencyConflictIs422() throws Exception {
        when(submit.submit(any())).thenThrow(new IdempotencyConflictException("clave-1"));
        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", "clave-1").content(LIMIT_BUY))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.type").value("urn:bookaf:problem:idempotency-conflict"))
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_CONFLICT"));
    }

    @Test
    @DisplayName("mercado detenido → 409 market-halted con haltedUntil")
    void haltIs409() throws Exception {
        when(submit.submit(any())).thenThrow(new MarketHaltedException(BKAF, Optional.of(T0.plusSeconds(15))));
        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(LIMIT_BUY))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("urn:bookaf:problem:market-halted"))
                .andExpect(jsonPath("$.code").value("MARKET_HALTED"))
                .andExpect(jsonPath("$.haltedUntil").value("2026-11-28T09:00:15Z"))
                .andExpect(jsonPath("$.requestId").isNotEmpty());
    }

    @Test
    @DisplayName("validación → 400 con la lista de campos y sin llamar al caso de uso")
    void validationIs400() throws Exception {
        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content("""
                        {"accountId":"DEMO-1","ticker":"BKAF","side":"BUY","type":"LIMIT","quantity":0}
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("urn:bookaf:problem:validation-error"))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.title").value("Petición no válida"))
                .andExpect(jsonPath("$.errors[0].field").value("quantity"))
                .andExpect(jsonPath("$.errors[0].message").value("La cantidad debe ser mayor que cero"));
        verifyNoInteractions(submit);
    }

    @Test
    @DisplayName("precio fuera de tick, lado desconocido y JSON roto → 400")
    void badValuesAre400() throws Exception {
        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content("""
                        {"accountId":"DEMO-1","ticker":"BKAF","side":"BUY","type":"LIMIT","quantity":1,"price":"10.001"}
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content("""
                        {"accountId":"DEMO-1","ticker":"BKAF","side":"HOLD","type":"LIMIT","quantity":1,"price":"10.00"}
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Valor de lado no válido: «HOLD» (BUY o SELL)"));
        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content("{roto"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        verifyNoInteractions(submit);
    }

    @Test
    @DisplayName("X-Request-Id: se genera si no llega y se respeta si llega")
    void requestId() throws Exception {
        when(books.tickers()).thenReturn(List.of(BKAF));
        mvc.perform(get("/api/tickers"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Request-Id", matchesPattern("[0-9a-f-]{36}")))
                .andExpect(jsonPath("$[0]").value("BKAF"));
        mvc.perform(get("/api/tickers").header("X-Request-Id", "mi-peticion-42"))
                .andExpect(header().string("X-Request-Id", "mi-peticion-42"));
        mvc.perform(get("/api/tickers").header("X-Request-Id", "no válido con espacios"))
                .andExpect(header().string("X-Request-Id", matchesPattern("[0-9a-f-]{36}")));
    }

    @Test
    @DisplayName("404 de orden inexistente y 403 al cancelar una orden ajena")
    void notFoundAndForbidden() throws Exception {
        when(books.order(OrderId.of("O-404"))).thenReturn(Optional.empty());
        mvc.perform(get("/api/orders/O-404"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.type").value("urn:bookaf:problem:order-not-found"));

        when(cancel.cancel(eq(USER), eq(OrderId.of("O-7"))))
                .thenThrow(new NotOrderOwnerException(USER, OrderId.of("O-7")));
        mvc.perform(delete("/api/orders/O-7").param("accountId", "DEMO-1"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_ORDER_OWNER"));

        when(cancel.cancel(eq(USER), eq(OrderId.of("O-8")))).thenThrow(new OrderNotFoundException(OrderId.of("O-8")));
        mvc.perform(delete("/api/orders/O-8").param("accountId", "DEMO-1"))
                .andExpect(status().isNotFound());

        mvc.perform(delete("/api/orders/O-8"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Falta el parámetro obligatorio «accountId»"));
    }

    @Test
    @DisplayName("GET /api/book/{ticker} devuelve niveles con precios como string")
    void book() throws Exception {
        when(books.snapshot(BKAF, 5)).thenReturn(new BookSnapshot(BKAF,
                List.of(new Level(Price.of("99.95"), Quantity.of(10), 2)),
                List.of(new Level(Price.of("100.05"), Quantity.of(10), 2)),
                Optional.of(Price.of("100.00")), Optional.of(Money.of("0.10")), MarketStatus.OPEN, Optional.empty()));
        mvc.perform(get("/api/book/bkaf").param("depth", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bids[0].price").value("99.95"))
                .andExpect(jsonPath("$.asks[0].quantity").value(10))
                .andExpect(jsonPath("$.spread").value("0.10"))
                .andExpect(jsonPath("$.status").value("OPEN"));
    }

    @Test
    @DisplayName("POST /api/demo/reset → 204 y GET /api/system/info")
    void resetAndInfo() throws Exception {
        mvc.perform(post("/api/demo/reset")).andExpect(status().isNoContent());
        verify(chaos).resetDemo();
        mvc.perform(get("/api/system/info"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profile").value("memory"))
                .andExpect(jsonPath("$.persistence").value("memoria"));
    }
}
