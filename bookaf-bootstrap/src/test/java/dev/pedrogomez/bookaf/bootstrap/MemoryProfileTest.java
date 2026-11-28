package dev.pedrogomez.bookaf.bootstrap;

import dev.pedrogomez.bookaf.application.port.in.CancelOrderUseCase;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderUseCase;
import dev.pedrogomez.bookaf.application.port.out.LedgerRepository;
import dev.pedrogomez.bookaf.application.port.out.MarketDataFeed;
import dev.pedrogomez.bookaf.bootstrap.trace.PortTracer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;

import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Arranque completo en el perfil por defecto (memoria) con servidor real. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "server.shutdown=immediate")
class MemoryProfileTest {

    @LocalServerPort
    int port;

    @Autowired
    ApplicationContext context;

    private ApiClient api;

    @BeforeEach
    void setUp() {
        api = new ApiClient(port);
    }

    @AfterEach
    void tearDown() {
        api.close();
    }

    @Test
    @DisplayName("un único bean por puerto, trazado, con el adaptador en memoria detrás")
    void wiring() {
        assertThat(context.getBeansOfType(SubmitOrderUseCase.class)).hasSize(1);
        assertThat(context.getBeansOfType(CancelOrderUseCase.class)).hasSize(1);
        assertThat(context.getBeansOfType(MarketDataFeed.class)).hasSize(1);
        LedgerRepository ledger = context.getBean(LedgerRepository.class);
        assertThat(PortTracer.isTraced(ledger)).isTrue();
        assertThat(PortTracer.unwrap(ledger).getClass().getSimpleName()).isEqualTo("InMemoryLedgerRepository");
    }

    @Test
    @DisplayName("órdenes LIMIT y MARKET (201), flash crash con halt (409 después), trazas por SSE y diario cuadrado")
    @SuppressWarnings("unchecked")
    void endToEnd() throws Exception {
        api.recordEvents();
        Thread.sleep(300);

        assertThat(api.get("/api/system/info").body()).containsEntry("profile", "memory")
                .containsEntry("persistence", "memoria");
        Map<String, Object> book = api.get("/api/book/BKAF?depth=5").body();
        assertThat((java.util.List<Object>) book.get("bids")).hasSize(5);

        ApiClient.Response limit = api.post("/api/orders", """
                {"accountId":"DEMO-1","ticker":"NOVA","side":"BUY","type":"LIMIT","quantity":5,"price":"42.00"}
                """, "X-Request-Id", "it-limit-1");
        assertThat(limit.status()).isEqualTo(201);
        assertThat(limit.raw().headers().firstValue("X-Request-Id")).contains("it-limit-1");

        ApiClient.Response market = api.post("/api/orders", """
                {"accountId":"DEMO-1","ticker":"NOVA","side":"BUY","type":"MARKET","quantity":3}
                """, "Idempotency-Key", "it-market-1");
        assertThat(market.status()).isEqualTo(201);
        assertThat((java.util.List<Object>) market.body().get("trades")).isNotEmpty();
        ApiClient.Response replay = api.post("/api/orders", """
                {"accountId":"DEMO-1","ticker":"NOVA","side":"BUY","type":"MARKET","quantity":3}
                """, "Idempotency-Key", "it-market-1");
        assertThat(replay.status()).isEqualTo(200);
        assertThat(replay.raw().headers().firstValue("Idempotent-Replayed")).contains("true");

        ApiClient.Response crash = api.post("/api/chaos/flash-crash", "{\"ticker\":\"BKAF\",\"percent\":\"0.12\"}");
        assertThat(crash.status()).isEqualTo(200);
        assertThat(crash.body()).containsEntry("haltTriggered", true).containsKey("haltedUntil")
                .containsKey("targetPrice");

        ApiClient.Response halted = api.post("/api/orders", """
                {"accountId":"DEMO-1","ticker":"BKAF","side":"BUY","type":"MARKET","quantity":1}
                """);
        assertThat(halted.status()).isEqualTo(409);
        assertThat(halted.body()).containsEntry("code", "MARKET_HALTED")
                .containsEntry("type", "urn:bookaf:problem:market-halted");

        Map<String, Object> integrity = api.get("/api/ledger/integrity").body();
        assertThat(integrity).containsEntry("balanced", true).containsEntry("chainIntact", true);

        assertThat(api.await(e -> e.type().equals("port.touched") && "it-limit-1".equals(e.payload().get("traceId"))
                && String.valueOf(e.payload().get("adapter")).startsWith("InMemory"), Duration.ofSeconds(5))).isTrue();
        assertThat(api.await(e -> e.type().equals("port.touched") && "it-limit-1".equals(e.payload().get("traceId"))
                && "DRIVING_ADAPTER".equals(e.payload().get("layer"))
                && "POST /api/orders".equals(e.payload().get("method")), Duration.ofSeconds(5))).isTrue();
        assertThat(api.await(e -> e.type().equals("trace.completed")
                && "it-limit-1".equals(e.payload().get("traceId")), Duration.ofSeconds(5))).isTrue();
        assertThat(api.await(e -> e.type().equals("market.halted"), Duration.ofSeconds(5))).isTrue();
        assertThat(api.await(e -> e.type().equals("chaos.applied"), Duration.ofSeconds(5))).isTrue();
    }
}
