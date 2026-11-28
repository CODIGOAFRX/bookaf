package dev.pedrogomez.bookaf.adapter.in.cli;

import dev.pedrogomez.bookaf.application.port.in.CancelOrderUseCase;
import dev.pedrogomez.bookaf.application.port.in.GetLedgerAuditUseCase;
import dev.pedrogomez.bookaf.application.port.in.GetOrderBookUseCase;
import dev.pedrogomez.bookaf.application.port.in.ReplayMarketUseCase;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderUseCase;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.ExitCodeGenerator;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import picocli.CommandLine;

import java.util.Arrays;
import java.util.List;

/**
 * Perfil {@code cli}: ejecuta picocli con los argumentos de arranque y deja el código de salida para
 * {@code SpringApplication.exit}. Se descartan los argumentos de configuración de Spring ({@code --spring.*},
 * {@code --server.*}, {@code --bookaf.*}, {@code --logging.*}, {@code --debug}).
 */
@Component
@Profile("cli")
public class CliRunner implements CommandLineRunner, ExitCodeGenerator {

    private static final List<String> SPRING_PREFIXES = List.of("--spring.", "--server.", "--bookaf.", "--logging.",
            "--management.");

    private final CommandLine commandLine;
    private int exitCode;

    public CliRunner(SubmitOrderUseCase submit, CancelOrderUseCase cancel, GetOrderBookUseCase books,
                     GetLedgerAuditUseCase audit, ReplayMarketUseCase replay) {
        this.commandLine = BookafCommands.commandLine(submit, cancel, books, audit, replay);
    }

    @Override
    public void run(String... args) {
        exitCode = commandLine.execute(picocliArgs(args));
    }

    static String[] picocliArgs(String... args) {
        return Arrays.stream(args)
                .filter(arg -> SPRING_PREFIXES.stream().noneMatch(arg::startsWith))
                .filter(arg -> !arg.equals("--debug") && !arg.equals("--trace"))
                .toArray(String[]::new);
    }

    @Override
    public int getExitCode() {
        return exitCode;
    }
}
