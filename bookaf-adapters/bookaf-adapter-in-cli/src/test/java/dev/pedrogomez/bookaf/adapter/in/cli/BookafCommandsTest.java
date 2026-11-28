package dev.pedrogomez.bookaf.adapter.in.cli;

import dev.pedrogomez.bookaf.application.fakes.FakeWorld;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import picocli.CommandLine;

import java.io.PrintWriter;
import java.io.StringWriter;

import static org.assertj.core.api.Assertions.assertThat;

/** Los comandos contra la aplicación real cableada con los dobles en memoria. */
class BookafCommandsTest {

    private FakeWorld world;
    private CommandLine cli;
    private StringWriter out;
    private StringWriter err;

    @BeforeEach
    void setUp() {
        world = FakeWorld.seeded();
        cli = BookafCommands.commandLine(world.orders, world.orders, world.queries, world.queries, world.replay);
        out = new StringWriter();
        err = new StringWriter();
        cli.setOut(new PrintWriter(out));
        cli.setErr(new PrintWriter(err));
        cli.setColorScheme(CommandLine.Help.defaultColorScheme(CommandLine.Help.Ansi.OFF));
    }

    @Test
    @DisplayName("submit + book: la orden descansa y aparece en el libro")
    void submitAndBook() {
        int code = cli.execute("submit", "--ticker", "bkaf", "--side", "buy", "-q", "10", "-p", "99.50");
        assertThat(code).isZero();
        assertThat(out.toString()).contains("Orden O-").contains("DEMO-1 BUY 10 BKAF LIMIT/GTC a 99.50").contains("NEW");

        assertThat(cli.execute("book", "BKAF")).isZero();
        assertThat(out.toString()).contains("BKAF · OPEN").contains("99.50");
    }

    @Test
    @DisplayName("un rechazo de riesgo sale con código 1 y el motivo en español")
    void riskRejection() {
        int code = cli.execute("submit", "-t", "BKAF", "-s", "BUY", "-q", "10", "-p", "150.00");
        assertThat(code).isEqualTo(BookafCommands.BUSINESS_ERROR);
        assertThat(err.toString()).startsWith("Orden rechazada por riesgo (FAT_FINGER)");
    }

    @Test
    @DisplayName("cancel de una orden propia y de una inexistente")
    void cancel() {
        cli.execute("submit", "-t", "NOVA", "-s", "SELL", "-q", "5", "-p", "42.60");
        String orderId = out.toString().replaceAll("(?s).*Orden (O-\\d+).*", "$1");
        assertThat(cli.execute("cancel", orderId)).isZero();
        assertThat(out.toString()).contains("Cancelada " + orderId).contains("CANCELLED");

        assertThat(cli.execute("cancel", "O-999999")).isEqualTo(BookafCommands.BUSINESS_ERROR);
        assertThat(err.toString()).contains("ORDER_NOT_FOUND");
    }

    @Test
    @DisplayName("audit verifica el diario sembrado")
    void audit() {
        assertThat(cli.execute("audit", "-n", "2")).isZero();
        assertThat(out.toString()).contains("cuadra: sí").contains("cadena íntegra: sí").contains("EUR: debe");
    }

    @Test
    @DisplayName("replay de la sesión de ejemplo envía las 40 órdenes y deja el diario íntegro")
    void replayBundledSession() {
        assertThat(cli.execute("replay", "classpath:replay/sesion-ejemplo.csv")).isZero();
        assertThat(out.toString()).contains("40 enviadas");
        assertThat(world.queries.integrity().ok()).isTrue();
        assertThat(world.queries.recentTrades(dev.pedrogomez.bookaf.application.service.DemoSeed.BKAF, 50)).isNotEmpty();
    }

    @Test
    @DisplayName("errores de uso en español con código 2; fichero inexistente con código 1")
    void usageErrors() {
        assertThat(cli.execute("submit", "--side", "BUY")).isEqualTo(2);
        assertThat(err.toString()).contains("Uso incorrecto:").contains("bookaf submit --help");
        assertThat(cli.execute("replay", "no-existe.csv")).isEqualTo(BookafCommands.BUSINESS_ERROR);
        assertThat(err.toString()).contains("No existe el fichero no-existe.csv");
    }

    @Test
    @DisplayName("la ayuda está en español")
    void helpInSpanish() {
        assertThat(cli.execute("--help")).isZero();
        assertThat(out.toString()).contains("Uso: bookaf").contains("Comandos:").contains("replay")
                .contains("Muestra esta ayuda y sale.");
    }

    @Test
    @DisplayName("el runner descarta los argumentos de Spring")
    void runnerFiltersSpringArgs() {
        assertThat(CliRunner.picocliArgs("--spring.profiles.active=cli", "book", "--spring.main.web-application-type=none",
                "BKAF", "--server.port=0")).containsExactly("book", "BKAF");
    }
}
