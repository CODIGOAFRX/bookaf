package dev.pedrogomez.bookaf.adapter.in.cli;

import dev.pedrogomez.bookaf.application.port.in.CancelOrderUseCase;
import dev.pedrogomez.bookaf.application.port.in.GetLedgerAuditUseCase;
import dev.pedrogomez.bookaf.application.port.in.GetOrderBookUseCase;
import dev.pedrogomez.bookaf.application.port.in.HistoricalOrder;
import dev.pedrogomez.bookaf.application.port.in.OrderRejectedException;
import dev.pedrogomez.bookaf.application.port.in.OrderView;
import dev.pedrogomez.bookaf.application.port.in.ReplayMarketUseCase;
import dev.pedrogomez.bookaf.application.port.in.ReplaySummary;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderCommand;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderResult;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderUseCase;
import dev.pedrogomez.bookaf.application.port.in.TradeView;
import dev.pedrogomez.bookaf.domain.book.BookSnapshot;
import dev.pedrogomez.bookaf.domain.book.Level;
import dev.pedrogomez.bookaf.domain.ledger.IntegrityReport;
import dev.pedrogomez.bookaf.domain.ledger.JournalEntry;
import dev.pedrogomez.bookaf.domain.ledger.Posting;
import dev.pedrogomez.bookaf.domain.order.OrderType;
import dev.pedrogomez.bookaf.domain.order.Side;
import dev.pedrogomez.bookaf.domain.order.TimeInForce;
import dev.pedrogomez.bookaf.domain.shared.AccountId;
import dev.pedrogomez.bookaf.domain.shared.DomainException;
import dev.pedrogomez.bookaf.domain.shared.OrderId;
import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Quantity;
import dev.pedrogomez.bookaf.domain.shared.Ticker;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.Spec;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.Callable;

/**
 * Comandos picocli de {@code bookaf}. Cada uno invoca un caso de uso y escribe un resumen legible.
 * Códigos de salida: 0 bien, 1 rechazo o error de negocio, 2 uso incorrecto (picocli).
 */
public final class BookafCommands {

    public static final int OK = 0;
    public static final int BUSINESS_ERROR = 1;

    private BookafCommands() {
    }

    /** Construye la línea de comandos con sus subcomandos ya cableados a los casos de uso. */
    public static CommandLine commandLine(SubmitOrderUseCase submit, CancelOrderUseCase cancel,
                                          GetOrderBookUseCase books, GetLedgerAuditUseCase audit,
                                          ReplayMarketUseCase replay) {
        CommandLine cli = new CommandLine(new Root());
        cli.addSubcommand("submit", new Submit(submit));
        cli.addSubcommand("cancel", new Cancel(cancel));
        cli.addSubcommand("book", new Book(books));
        cli.addSubcommand("audit", new Audit(audit));
        cli.addSubcommand("replay", new Replay(replay, new HistoricalOrderCsvParser()));
        cli.setResourceBundle(new HelpTexts());
        cli.setParameterExceptionHandler((exception, args) -> {
            CommandLine failed = exception.getCommandLine();
            PrintWriter err = failed.getErr();
            err.println("Uso incorrecto: " + exception.getMessage());
            err.println("Prueba «" + failed.getCommandSpec().qualifiedName() + " --help» para ver las opciones.");
            err.flush();
            return failed.getCommandSpec().exitCodeOnInvalidInput();
        });
        cli.setExecutionExceptionHandler((exception, commandLine, parseResult) -> {
            PrintWriter err = commandLine.getErr();
            if (exception instanceof OrderRejectedException rejected) {
                err.println("Orden rechazada por riesgo (" + rejected.code() + "): " + rejected.detail());
            } else if (exception instanceof DomainException domain) {
                err.println("Error (" + domain.code() + "): " + domain.getMessage());
            } else if (exception instanceof IllegalArgumentException invalid) {
                err.println("Datos no válidos: " + invalid.getMessage());
            } else {
                err.println("Error inesperado: " + exception);
            }
            err.flush();
            return BUSINESS_ERROR;
        });
        return cli;
    }

    @Command(name = "bookaf", mixinStandardHelpOptions = true, synopsisHeading = "Uso: ",
            optionListHeading = "%nOpciones:%n", parameterListHeading = "%nParámetros:%n", version = "BookAF 0.1.0",
            description = "Motor de órdenes BookAF desde la línea de comandos.",
            commandListHeading = "%nComandos:%n",
            synopsisSubcommandLabel = "COMANDO",
            usageHelpAutoWidth = true)
    static final class Root implements Runnable {

        @Spec
        CommandSpec spec;

        @Override
        public void run() {
            spec.commandLine().usage(spec.commandLine().getOut());
        }
    }

    // ------------------------------------------------------------------ submit

    @Command(name = "submit", mixinStandardHelpOptions = true, synopsisHeading = "Uso: ",
            optionListHeading = "%nOpciones:%n", parameterListHeading = "%nParámetros:%n",
            description = "Envía una orden. Tipos: LIMIT, MARKET, IOC (LIMIT+IOC) y FOK (LIMIT+FOK).")
    static final class Submit implements Callable<Integer> {

        private final SubmitOrderUseCase submit;

        @Spec
        CommandSpec spec;

        @Option(names = {"-a", "--account"}, defaultValue = "DEMO-1", description = "Cuenta (por defecto: ${DEFAULT-VALUE}).")
        String account;

        @Option(names = {"-t", "--ticker"}, required = true, description = "Ticker, p. ej. BKAF.")
        String ticker;

        @Option(names = {"-s", "--side"}, required = true, description = "BUY o SELL.")
        String side;

        @Option(names = "--type", defaultValue = "LIMIT", description = "LIMIT, MARKET, IOC o FOK (por defecto: ${DEFAULT-VALUE}).")
        String type;

        @Option(names = "--tif", description = "GTC, IOC o FOK. Por defecto GTC en LIMIT e IOC en MARKET.")
        String tif;

        @Option(names = {"-q", "--quantity"}, required = true, description = "Número de títulos.")
        long quantity;

        @Option(names = {"-p", "--price"}, description = "Precio límite con dos decimales, p. ej. 100.25.")
        String price;

        @Option(names = {"-k", "--idempotency-key"}, description = "Clave de idempotencia opcional.")
        String idempotencyKey;

        Submit(SubmitOrderUseCase submit) {
            this.submit = submit;
        }

        @Override
        public Integer call() {
            String rawType = type.trim().toUpperCase(Locale.ROOT);
            OrderType orderType;
            TimeInForce timeInForce;
            if (rawType.equals("IOC") || rawType.equals("FOK")) {
                orderType = OrderType.LIMIT;
                timeInForce = TimeInForce.valueOf(rawType);
            } else {
                orderType = parse(OrderType.class, rawType, "--type");
                timeInForce = tif == null ? (orderType == OrderType.MARKET ? TimeInForce.IOC : TimeInForce.GTC)
                        : parse(TimeInForce.class, tif, "--tif");
            }
            SubmitOrderCommand command = new SubmitOrderCommand(Optional.ofNullable(idempotencyKey),
                    AccountId.of(account.toUpperCase(Locale.ROOT)), Ticker.of(ticker.toUpperCase(Locale.ROOT)),
                    parse(Side.class, side, "--side"), orderType, timeInForce, Quantity.of(quantity),
                    Optional.ofNullable(price).map(Price::of));
            SubmitOrderResult result = submit.submit(command);
            PrintWriter out = spec.commandLine().getOut();
            out.println((result.replayed() ? "Repetición idempotente de " : "Orden ") + describe(result.order()));
            for (TradeView trade : result.trades()) {
                out.println("  trade " + trade.id().value() + ": " + trade.quantity().units() + " a " + trade.price()
                        + " (nocional " + trade.notional() + " EUR)");
            }
            if (result.haltTriggered()) {
                out.println("  La banda de volatilidad ha detenido el mercado de " + result.order().ticker() + ".");
            }
            out.flush();
            return OK;
        }
    }

    // ------------------------------------------------------------------ cancel

    @Command(name = "cancel", mixinStandardHelpOptions = true, synopsisHeading = "Uso: ",
            optionListHeading = "%nOpciones:%n", parameterListHeading = "%nParámetros:%n", description = "Cancela una orden en reposo.")
    static final class Cancel implements Callable<Integer> {

        private final CancelOrderUseCase cancel;

        @Spec
        CommandSpec spec;

        @Parameters(index = "0", paramLabel = "ORDEN", description = "Id de la orden, p. ej. O-42.")
        String orderId;

        @Option(names = {"-a", "--account"}, defaultValue = "DEMO-1", description = "Cuenta propietaria (por defecto: ${DEFAULT-VALUE}).")
        String account;

        Cancel(CancelOrderUseCase cancel) {
            this.cancel = cancel;
        }

        @Override
        public Integer call() {
            OrderView order = cancel.cancel(AccountId.of(account.toUpperCase(Locale.ROOT)), OrderId.of(orderId));
            spec.commandLine().getOut().println("Cancelada " + describe(order));
            spec.commandLine().getOut().flush();
            return OK;
        }
    }

    // ------------------------------------------------------------------ book

    @Command(name = "book", mixinStandardHelpOptions = true, synopsisHeading = "Uso: ",
            optionListHeading = "%nOpciones:%n", parameterListHeading = "%nParámetros:%n", description = "Muestra el libro de un ticker.")
    static final class Book implements Callable<Integer> {

        private final GetOrderBookUseCase books;

        @Spec
        CommandSpec spec;

        @Parameters(index = "0", paramLabel = "TICKER", description = "Ticker, p. ej. BKAF.")
        String ticker;

        @Option(names = {"-d", "--depth"}, defaultValue = "10", description = "Niveles por lado (por defecto: ${DEFAULT-VALUE}).")
        int depth;

        Book(GetOrderBookUseCase books) {
            this.books = books;
        }

        @Override
        public Integer call() {
            BookSnapshot book = books.snapshot(Ticker.of(ticker.toUpperCase(Locale.ROOT)), depth);
            PrintWriter out = spec.commandLine().getOut();
            out.println(book.ticker() + " · " + book.status()
                    + book.haltedUntil().map(until -> " hasta " + until).orElse("")
                    + " · último " + book.lastPrice().map(Price::toString).orElse("—")
                    + " · spread " + book.spread().map(Object::toString).orElse("—"));
            out.printf("%12s %8s | %-8s %-12s%n", "cantidad", "compra", "venta", "cantidad");
            int rows = Math.max(book.bids().size(), book.asks().size());
            for (int i = 0; i < rows; i++) {
                Level bid = i < book.bids().size() ? book.bids().get(i) : null;
                Level ask = i < book.asks().size() ? book.asks().get(i) : null;
                out.printf("%12s %8s | %-8s %-12s%n",
                        bid == null ? "" : bid.total().units(), bid == null ? "" : bid.price(),
                        ask == null ? "" : ask.price(), ask == null ? "" : ask.total().units());
            }
            if (rows == 0) {
                out.println("  (libro vacío)");
            }
            out.flush();
            return OK;
        }
    }

    // ------------------------------------------------------------------ audit

    @Command(name = "audit", mixinStandardHelpOptions = true, synopsisHeading = "Uso: ",
            optionListHeading = "%nOpciones:%n", parameterListHeading = "%nParámetros:%n",
            description = "Verifica el diario (cuadre por activo y cadena de hashes) y lista los últimos asientos.")
    static final class Audit implements Callable<Integer> {

        private final GetLedgerAuditUseCase audit;

        @Spec
        CommandSpec spec;

        @Option(names = {"-n", "--limit"}, defaultValue = "10", description = "Asientos a mostrar (por defecto: ${DEFAULT-VALUE}).")
        int limit;

        Audit(GetLedgerAuditUseCase audit) {
            this.audit = audit;
        }

        @Override
        public Integer call() {
            IntegrityReport report = audit.integrity();
            PrintWriter out = spec.commandLine().getOut();
            out.println("Diario: " + report.entries() + " asientos · cuadra: " + siNo(report.balanced())
                    + " · cadena íntegra: " + siNo(report.chainIntact())
                    + report.firstBrokenSequence().map(seq -> " (rota en el asiento " + seq + ")").orElse(""));
            report.totalDebits().forEach((asset, debit) -> out.println("  " + asset + ": debe " + debit.toPlainString()
                    + " · haber " + report.totalCredits().getOrDefault(asset, java.math.BigDecimal.ZERO).toPlainString()));
            for (JournalEntry entry : audit.recentEntries(limit)) {
                out.println(entry.id().value() + " #" + entry.sequence() + " " + entry.kind() + " · "
                        + entry.description() + " · " + entry.hash().substring(0, 12) + "…");
                for (Posting posting : entry.postings()) {
                    out.println("    " + posting.direction() + " " + posting.account().canonical() + " "
                            + posting.amount().toPlainString());
                }
            }
            out.flush();
            return report.ok() ? OK : BUSINESS_ERROR;
        }
    }

    // ------------------------------------------------------------------ replay

    @Command(name = "replay", mixinStandardHelpOptions = true, synopsisHeading = "Uso: ",
            optionListHeading = "%nOpciones:%n", parameterListHeading = "%nParámetros:%n",
            description = {"Reproduce un histórico CSV: offset_ms,account,ticker,side,type,tif,quantity,price.",
                    "Usa classpath:replay/sesion-ejemplo.csv para la sesión de ejemplo incluida."})
    static final class Replay implements Callable<Integer> {

        static final String CLASSPATH_PREFIX = "classpath:";

        private final ReplayMarketUseCase replay;
        private final HistoricalOrderCsvParser parser;

        @Spec
        CommandSpec spec;

        @Parameters(index = "0", paramLabel = "CSV", description = "Ruta del fichero CSV o classpath:<recurso>.")
        String csv;

        Replay(ReplayMarketUseCase replay, HistoricalOrderCsvParser parser) {
            this.replay = replay;
            this.parser = parser;
        }

        @Override
        public Integer call() throws IOException {
            List<HistoricalOrder> orders;
            try (Reader reader = open(csv)) {
                orders = parser.parse(reader);
            }
            ReplaySummary summary = replay.replay(orders);
            PrintWriter out = spec.commandLine().getOut();
            out.println("Replay de " + csv + ": " + summary.submitted() + " enviadas, " + summary.accepted()
                    + " aceptadas, " + summary.rejected() + " rechazadas, " + summary.trades() + " trades, "
                    + summary.halts() + " halts.");
            out.flush();
            return OK;
        }

        static Reader open(String location) throws IOException {
            if (location.startsWith(CLASSPATH_PREFIX)) {
                String resource = location.substring(CLASSPATH_PREFIX.length()).replaceFirst("^/", "");
                InputStream in = Replay.class.getClassLoader().getResourceAsStream(resource);
                if (in == null) {
                    throw new IllegalArgumentException("No existe el recurso " + location);
                }
                return new InputStreamReader(in, StandardCharsets.UTF_8);
            }
            try {
                return Files.newBufferedReader(Path.of(location), StandardCharsets.UTF_8);
            } catch (NoSuchFileException e) {
                throw new IllegalArgumentException("No existe el fichero " + location);
            }
        }
    }

    /** Textos en español de las opciones estándar de ayuda y versión. */
    static final class HelpTexts extends java.util.ListResourceBundle {
        @Override
        protected Object[][] getContents() {
            return new Object[][]{
                    {"mixinStandardHelpOptions.help", "Muestra esta ayuda y sale."},
                    {"mixinStandardHelpOptions.version", "Muestra la versión y sale."},
            };
        }
    }

    // ------------------------------------------------------------------ utilidades

    static String describe(OrderView o) {
        return o.id().value() + " · " + o.accountId() + " " + o.side() + " " + o.original().units() + " "
                + o.ticker() + " " + o.type() + "/" + o.tif()
                + o.limitPrice().map(p -> " a " + p).orElse("")
                + " · " + o.status() + " (ejecutadas " + o.filled().units() + ", pendientes " + o.remaining().units() + ")"
                + o.cancelReason().map(reason -> " · motivo " + reason).orElse("");
    }

    private static String siNo(boolean value) {
        return value ? "sí" : "NO";
    }

    private static <E extends Enum<E>> E parse(Class<E> type, String raw, String option) {
        try {
            return Enum.valueOf(type, raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("valor no válido para " + option + ": «" + raw + "»");
        }
    }
}
