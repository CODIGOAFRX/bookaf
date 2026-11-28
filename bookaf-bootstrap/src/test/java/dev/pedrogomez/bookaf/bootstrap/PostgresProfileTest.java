package dev.pedrogomez.bookaf.bootstrap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Arranque en el perfil postgres con Testcontainers: JPA, Flyway, outbox y trazas por SSE. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "server.shutdown=immediate")
@ActiveProfiles("postgres")
class PostgresProfileTest {

    /**
     * Contenedor único arrancado a mano y sin parar al acabar la clase: el contexto de Spring queda en caché hasta
     * que sale la JVM, y si la base se apagara antes, el relay, el housekeeping y el simulador se quedarían 30 s
     * esperando a Hikari en el apagado (surefire acababa matando la JVM). Ryuk lo retira al terminar.
     */
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    static {
        POSTGRES.start();
    }

    @LocalServerPort
    int port;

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
    @DisplayName("orden 201, trazas con adaptadores Jpa*, eventos del outbox por SSE y diario cuadrado")
    void endToEnd() throws Exception {
        api.recordEvents();
        Thread.sleep(300);

        assertThat(api.get("/api/system/info").body()).containsEntry("profile", "postgres")
                .containsEntry("persistence", "postgresql");

        ApiClient.Response order = api.post("/api/orders", """
                {"accountId":"DEMO-1","ticker":"BKAF","side":"BUY","type":"MARKET","quantity":2}
                """, "X-Request-Id", "it-pg-1");
        assertThat(order.status()).isEqualTo(201);

        assertThat(api.await(e -> e.type().equals("port.touched") && "it-pg-1".equals(e.payload().get("traceId"))
                && String.valueOf(e.payload().get("adapter")).startsWith("Jpa"), Duration.ofSeconds(10))).isTrue();
        assertThat(api.await(e -> e.type().equals("trace.completed")
                && "it-pg-1".equals(e.payload().get("traceId")), Duration.ofSeconds(10))).isTrue();
        // Los eventos de dominio llegan por el outbox (relay cada 100 ms).
        assertThat(api.await(e -> e.type().equals("trade.executed")
                && "DEMO-1".equals(e.payload().get("buyAccount")), Duration.ofSeconds(10))).isTrue();

        Map<String, Object> integrity = api.get("/api/ledger/integrity").body();
        assertThat(integrity).containsEntry("balanced", true).containsEntry("chainIntact", true);
    }
}
