package dev.pedrogomez.bookaf.adapter.out.marketsim;

import dev.pedrogomez.bookaf.application.port.in.CancelOrderUseCase;
import dev.pedrogomez.bookaf.application.port.in.EventEnvelope;
import dev.pedrogomez.bookaf.application.port.in.GetOrderBookUseCase;
import dev.pedrogomez.bookaf.application.port.in.StreamEventsUseCase;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderCommand;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderResult;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderUseCase;
import dev.pedrogomez.bookaf.application.port.in.Subscription;
import dev.pedrogomez.bookaf.application.port.out.MarketDataFeed;
import dev.pedrogomez.bookaf.domain.book.BookSnapshot;
import dev.pedrogomez.bookaf.domain.book.MarketHaltedException;
import dev.pedrogomez.bookaf.domain.breaker.MarketStatus;
import dev.pedrogomez.bookaf.domain.order.OrderStatus;
import dev.pedrogomez.bookaf.domain.order.Side;
import dev.pedrogomez.bookaf.domain.order.TimeInForce;
import dev.pedrogomez.bookaf.domain.shared.AccountId;
import dev.pedrogomez.bookaf.domain.shared.DomainException;
import dev.pedrogomez.bookaf.domain.shared.OrderId;
import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Quantity;
import dev.pedrogomez.bookaf.domain.shared.Ticker;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Simulador de creadores de mercado (§5). Cada {@link Config#interval()} los market makers recotizan, por ticker,
 * {@link Config#levelsPerSide()} niveles por lado a {@link Config#levelSpacing()} del precio justo, que sigue un paseo
 * aleatorio suave (±1 céntimo) con reversión hacia el último precio negociado. Todas las órdenes pasan por los casos
 * de uso ({@link SubmitOrderUseCase}, {@link CancelOrderUseCase}); el riesgo y el ledger se aplican como a cualquiera.
 *
 * <ul>
 *   <li>Solo recotiza lo que cambia: una cotización que sigue intacta (mismo precio, sin ejecuciones) se mantiene.
 *       Las ejecuciones se detectan escuchando {@code trade.executed}.</li>
 *   <li>Con el mercado {@code HALTED} no toca el ticker (ni cancela ni envía).</li>
 *   <li>Con la liquidez desactivada retira sus órdenes y deja de cotizar.</li>
 *   <li>Los precios se calculan en céntimos enteros: nada de coma flotante.</li>
 * </ul>
 *
 * <p>Concurrencia: los ticks corren en un único hilo propio. {@link #reseed()} puede llegar desde otro hilo (el reset
 * de demo, con el sequencer tomado), así que el simulador nunca bloquea un cerrojo propio mientras llama a un caso de
 * uso; un contador de generación invalida el trabajo de un tick que se cruce con un reseed o una retirada.
 */
public final class MarketMakerSimulator implements MarketDataFeed {

    private static final System.Logger LOG = System.getLogger(MarketMakerSimulator.class.getName());

    /**
     * Parámetros del simulador.
     *
     * @param makers        cuentas que cotizan (todas en los mismos niveles, en este orden FIFO)
     * @param levelSizes    tamaño de cada cuenta en cada nivel, del mejor al peor (creciente)
     * @param levelSpacing  distancia entre niveles y desde el precio justo al mejor nivel
     * @param reversionDivisor el precio justo se acerca {@code 1/n} de la distancia al último precio en cada tick
     * @param requoteThresholdCents histéresis: con las cotizaciones intactas solo se recotiza si el precio justo se
     *                              ha alejado al menos esto (en céntimos) del precio con el que se cotizó
     */
    public record Config(List<AccountId> makers, List<Long> levelSizes, BigDecimal levelSpacing, Duration interval,
                         long seed, int reversionDivisor, long requoteThresholdCents) {

        public static final Config DEFAULT = new Config(
                List.of(AccountId.of("MM-1"), AccountId.of("MM-2")),
                List.of(5L, 10L, 15L, 20L, 25L),
                new BigDecimal("0.05"),
                Duration.ofMillis(400),
                20_261_128L,
                5,
                2);

        public Config {
            makers = List.copyOf(makers);
            levelSizes = List.copyOf(levelSizes);
            Objects.requireNonNull(levelSpacing, "levelSpacing");
            Objects.requireNonNull(interval, "interval");
            if (makers.isEmpty() || levelSizes.isEmpty()) {
                throw new IllegalArgumentException("Hacen falta market makers y niveles");
            }
            if (levelSizes.stream().anyMatch(size -> size < 1)) {
                throw new IllegalArgumentException("Los tamaños de nivel deben ser positivos");
            }
            if (levelSpacing.signum() <= 0 || levelSpacing.stripTrailingZeros().scale() > Price.SCALE) {
                throw new IllegalArgumentException("La distancia entre niveles debe ser un múltiplo positivo del tick");
            }
            if (interval.isNegative() || interval.isZero()) {
                throw new IllegalArgumentException("El intervalo debe ser positivo");
            }
            if (reversionDivisor < 1) {
                throw new IllegalArgumentException("reversionDivisor < 1");
            }
            if (requoteThresholdCents < 1) {
                throw new IllegalArgumentException("requoteThresholdCents < 1");
            }
        }

        public int levelsPerSide() {
            return levelSizes.size();
        }

        long spacingCents() {
            return levelSpacing.movePointRight(Price.SCALE).longValueExact();
        }
    }

    /** Cotización viva de un market maker. */
    public record Quote(OrderId orderId, AccountId maker, Side side, long priceCents, long quantity) {
        boolean sameAs(Target target) {
            return maker.equals(target.maker()) && side == target.side() && priceCents == target.priceCents()
                    && quantity == target.quantity();
        }
    }

    /** Cotización deseada. */
    record Target(AccountId maker, Side side, long priceCents, long quantity) {
    }

    private final SubmitOrderUseCase submit;
    private final CancelOrderUseCase cancel;
    private final GetOrderBookUseCase queries;
    private final Config config;
    private final Random random;
    private final Set<String> makers;

    private final Object lock = new Object();
    private long generation;
    private final Map<Ticker, List<Quote>> resting = new ConcurrentHashMap<>();
    private final Map<Ticker, Long> fairCents = new ConcurrentHashMap<>();
    /** Precio justo con el que se colocó la escalera vigente de cada ticker. */
    private final Map<Ticker, Long> quotedFairCents = new ConcurrentHashMap<>();
    /** Órdenes de los market makers que han casado desde la última vez que se miraron. */
    private final Set<OrderId> touched = ConcurrentHashMap.newKeySet();

    private volatile boolean enabled = true;
    private final Subscription subscription;
    private ScheduledExecutorService scheduler;

    public MarketMakerSimulator(SubmitOrderUseCase submit, CancelOrderUseCase cancel, GetOrderBookUseCase queries,
                                StreamEventsUseCase events, Config config) {
        this.submit = Objects.requireNonNull(submit, "submit");
        this.cancel = Objects.requireNonNull(cancel, "cancel");
        this.queries = Objects.requireNonNull(queries, "queries");
        this.config = Objects.requireNonNull(config, "config");
        this.random = new Random(config.seed());
        this.makers = config.makers().stream().map(AccountId::value).collect(java.util.stream.Collectors.toUnmodifiableSet());
        this.subscription = Objects.requireNonNull(events, "events").subscribe(this::onEvent);
    }

    // ------------------------------------------------------------------ ciclo de vida

    /** Arranca los ticks periódicos (idempotente). */
    public synchronized void start() {
        if (scheduler != null) {
            return;
        }
        scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "bookaf-market-sim");
            thread.setDaemon(true);
            return thread;
        });
        long period = config.interval().toMillis();
        scheduler.scheduleWithFixedDelay(this::safeTick, period, period, TimeUnit.MILLISECONDS);
    }

    /** Detiene los ticks y espera a que termine el que esté en curso (idempotente). No retira las órdenes. */
    public synchronized void stop() {
        if (scheduler == null) {
            return;
        }
        scheduler.shutdownNow();
        try {
            if (!scheduler.awaitTermination(5, TimeUnit.SECONDS)) {
                LOG.log(System.Logger.Level.WARNING, "El simulador de mercado no se detuvo a tiempo");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        scheduler = null;
    }

    /** Para los ticks y cancela la suscripción a eventos. */
    public void close() {
        stop();
        subscription.close();
    }

    public synchronized boolean isRunning() {
        return scheduler != null;
    }

    // ------------------------------------------------------------------ MarketDataFeed

    @Override
    public void setLiquidityEnabled(boolean enabled) {
        this.enabled = enabled;
        if (!enabled) {
            withdrawAll();
        }
    }

    @Override
    public boolean liquidityEnabled() {
        return enabled;
    }

    /**
     * Libro inicial determinista: en cada ticker, alrededor del último precio (el de apertura tras un reset), niveles a
     * {@link Config#levelSpacing()} con tamaños crecientes ({@code 10, 20, 30, 40, 50} acumulando los dos market makers
     * con la configuración por defecto), de modo que una MARKET de 50 barre 3 niveles. Si la liquidez está
     * desactivada, solo reinicia el estado interno. Se ejecuta en el hilo que llama.
     */
    @Override
    public void reseed() {
        long gen;
        synchronized (lock) {
            gen = ++generation;
            resting.clear();
            fairCents.clear();
            quotedFairCents.clear();
            touched.clear();
        }
        if (!enabled) {
            return;
        }
        for (Ticker ticker : queries.tickers()) {
            BookSnapshot snapshot = queries.snapshot(ticker, 1);
            Optional<Price> reference = snapshot.lastPrice();
            if (reference.isEmpty() || snapshot.status() == MarketStatus.HALTED) {
                continue;
            }
            long fair = cents(reference.get());
            fairCents.put(ticker, fair);
            quotedFairCents.put(ticker, fair);
            List<Quote> placed = place(ticker, ladder(fair));
            install(ticker, gen, placed);
        }
    }

    // ------------------------------------------------------------------ ticks

    private void safeTick() {
        try {
            tick();
        } catch (RuntimeException e) {
            LOG.log(System.Logger.Level.WARNING, "Fallo en el tick del simulador de mercado", e);
        }
    }

    /** Un ciclo de recotización (público para poder probarlo sin hilos). */
    public void tick() {
        if (!enabled) {
            return;
        }
        long gen;
        synchronized (lock) {
            gen = generation;
        }
        for (Ticker ticker : queries.tickers()) {
            try {
                requote(ticker, gen);
            } catch (DomainException e) {
                LOG.log(System.Logger.Level.DEBUG, "Recotización de " + ticker + " interrumpida: " + e.getMessage());
            }
        }
    }

    private void requote(Ticker ticker, long gen) {
        BookSnapshot snapshot = queries.snapshot(ticker, 1);
        if (snapshot.status() == MarketStatus.HALTED) {
            return;
        }
        Long previous = fairCents.get(ticker);
        long fair;
        if (previous == null) {
            Optional<Price> reference = snapshot.lastPrice().or(() -> midOf(snapshot));
            if (reference.isEmpty()) {
                return;
            }
            fair = cents(reference.get());
        } else {
            fair = nextFair(previous, snapshot.lastPrice().map(MarketMakerSimulator::cents).orElse(previous));
        }
        fairCents.put(ticker, fair);

        // Histéresis: si la escalera sigue completa e intacta y el precio justo apenas se ha movido, no se toca.
        List<Quote> current = resting.getOrDefault(ticker, List.of());
        Long quotedAt = quotedFairCents.get(ticker);
        boolean ladderIntact = current.size() == ladder(fair).size()
                && current.stream().noneMatch(q -> touched.contains(q.orderId()));
        if (ladderIntact && quotedAt != null && Math.abs(fair - quotedAt) < config.requoteThresholdCents()) {
            return;
        }
        quotedFairCents.put(ticker, fair);

        List<Target> wanted = new ArrayList<>(ladder(fair));
        List<Quote> kept = new ArrayList<>();
        List<Quote> stale = new ArrayList<>();
        for (Quote quote : resting.getOrDefault(ticker, List.of())) {
            boolean intact = !touched.remove(quote.orderId());
            Optional<Target> same = wanted.stream().filter(quote::sameAs).findFirst();
            if (intact && same.isPresent()) {
                kept.add(quote);
                wanted.remove(same.get());
            } else {
                stale.add(quote);
            }
        }
        // Primero las cotizaciones nuevas y después la retirada de las viejas, para que la profundidad de un lado
        // nunca pase por cero. Solo se retiran antes las viejas que cruzarían con la escalera nueva (evita que los
        // market makers casen entre sí).
        long maxNewBid = wanted.stream().filter(t -> t.side() == Side.BUY).mapToLong(Target::priceCents).max().orElse(Long.MIN_VALUE);
        long minNewAsk = wanted.stream().filter(t -> t.side() == Side.SELL).mapToLong(Target::priceCents).min().orElse(Long.MAX_VALUE);
        List<Quote> crossing = stale.stream()
                .filter(q -> q.side() == Side.SELL ? q.priceCents() <= maxNewBid : q.priceCents() >= minNewAsk)
                .toList();
        crossing.forEach(this::cancelQuietly);
        List<Quote> placed = place(ticker, wanted);
        stale.stream().filter(q -> !crossing.contains(q)).forEach(this::cancelQuietly);
        List<Quote> all = new ArrayList<>(kept);
        all.addAll(placed);
        install(ticker, gen, all);
    }

    /** Paseo aleatorio de ±1 céntimo con reversión hacia el último precio; nunca baja del peor nivel posible. */
    long nextFair(long fair, long lastTraded) {
        long reversion = (lastTraded - fair) / config.reversionDivisor();
        // −1, 0, 0, +1: simétrico y la mitad de los ticks sin cambio (así las cotizaciones intactas se conservan).
        long noise = switch (random.nextInt(4)) {
            case 0 -> -1;
            case 1 -> 1;
            default -> 0;
        };
        long minimum = config.spacingCents() * config.levelsPerSide() + 1;
        return Math.max(minimum, fair + reversion + noise);
    }

    /** Niveles deseados alrededor de {@code fair}: bids y asks a {@code i·spacing}, i = 1..n. */
    List<Target> ladder(long fair) {
        List<Target> targets = new ArrayList<>();
        long spacing = config.spacingCents();
        for (int level = 0; level < config.levelsPerSide(); level++) {
            long size = config.levelSizes().get(level);
            long bid = fair - spacing * (level + 1);
            long ask = fair + spacing * (level + 1);
            for (AccountId maker : config.makers()) {
                if (bid > 0) {
                    targets.add(new Target(maker, Side.BUY, bid, size));
                }
                targets.add(new Target(maker, Side.SELL, ask, size));
            }
        }
        return targets;
    }

    private List<Quote> place(Ticker ticker, List<Target> targets) {
        List<Quote> placed = new ArrayList<>();
        for (Target target : targets) {
            try {
                SubmitOrderResult result = submit.submit(SubmitOrderCommand.limit(target.maker(), ticker,
                        target.side(), Quantity.of(target.quantity()), price(target.priceCents()), TimeInForce.GTC));
                OrderStatus status = result.order().status();
                if (status == OrderStatus.NEW) {
                    placed.add(new Quote(result.order().id(), target.maker(), target.side(), target.priceCents(),
                            target.quantity()));
                } else if (status == OrderStatus.PARTIALLY_FILLED) {
                    // Casó al entrar: se registra como tocada para recotizarla en el siguiente tick.
                    Quote quote = new Quote(result.order().id(), target.maker(), target.side(), target.priceCents(),
                            target.quantity());
                    touched.add(quote.orderId());
                    placed.add(quote);
                }
            } catch (MarketHaltedException e) {
                break;
            } catch (DomainException | IllegalArgumentException e) {
                LOG.log(System.Logger.Level.DEBUG, "Cotización rechazada en " + ticker + ": " + e.getMessage());
            }
        }
        return placed;
    }

    /** Registra las cotizaciones si nadie ha invalidado la generación; si no, las retira. */
    private void install(Ticker ticker, long gen, List<Quote> quotes) {
        boolean current;
        synchronized (lock) {
            current = generation == gen;
            if (current) {
                resting.put(ticker, List.copyOf(quotes));
            }
        }
        if (!current) {
            quotes.forEach(this::cancelQuietly);
        }
    }

    private void withdrawAll() {
        List<Quote> all = new ArrayList<>();
        synchronized (lock) {
            generation++;
            resting.values().forEach(all::addAll);
            resting.clear();
        }
        all.forEach(this::cancelQuietly);
    }

    private void cancelQuietly(Quote quote) {
        try {
            cancel.cancel(quote.maker(), quote.orderId());
        } catch (DomainException e) {
            // Ya ejecutada o retirada por un reset: no hay nada que cancelar.
        } finally {
            touched.remove(quote.orderId());
        }
    }

    private void onEvent(EventEnvelope event) {
        if (!EventEnvelope.TRADE_EXECUTED.equals(event.type())) {
            return;
        }
        markTouched(event.payload().get("buyAccount"), event.payload().get("buyOrderId"));
        markTouched(event.payload().get("sellAccount"), event.payload().get("sellOrderId"));
    }

    /** Se filtra por cuenta (no por las cotizaciones registradas) para no perder fills de órdenes recién enviadas. */
    private void markTouched(Object account, Object orderId) {
        if (account instanceof String a && orderId instanceof String id && makers.contains(a)) {
            touched.add(OrderId.of(id));
        }
    }

    /** Cotizaciones vivas registradas por ticker (para tests y diagnóstico). */
    public Map<Ticker, List<Quote>> restingQuotes() {
        return Map.copyOf(resting);
    }

    /** Precio justo actual por ticker. */
    public Optional<Price> fairPrice(Ticker ticker) {
        return Optional.ofNullable(fairCents.get(ticker)).map(MarketMakerSimulator::price);
    }

    private static Optional<Price> midOf(BookSnapshot snapshot) {
        if (snapshot.bids().isEmpty() || snapshot.asks().isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(Price.midpoint(snapshot.bids().getFirst().price(), snapshot.asks().getFirst().price()));
    }

    static long cents(Price price) {
        return price.value().movePointRight(Price.SCALE).longValueExact();
    }

    static Price price(long cents) {
        return Price.of(BigDecimal.valueOf(cents, Price.SCALE));
    }
}
