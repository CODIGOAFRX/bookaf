package dev.pedrogomez.bookaf.application.service;

import dev.pedrogomez.bookaf.application.port.in.CancelOrderUseCase;
import dev.pedrogomez.bookaf.application.port.in.ChaosOutcome;
import dev.pedrogomez.bookaf.application.port.in.ManageChaosUseCase;
import dev.pedrogomez.bookaf.application.port.in.OrderRejectedException;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderCommand;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderResult;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderUseCase;
import dev.pedrogomez.bookaf.application.port.out.AccountRepository;
import dev.pedrogomez.bookaf.application.port.out.ClockPort;
import dev.pedrogomez.bookaf.application.port.out.EventPublisher;
import dev.pedrogomez.bookaf.application.port.out.IdempotencyStore;
import dev.pedrogomez.bookaf.application.port.out.LedgerRepository;
import dev.pedrogomez.bookaf.application.port.out.MarketDataFeed;
import dev.pedrogomez.bookaf.application.port.out.OrderBookRepository;
import dev.pedrogomez.bookaf.application.port.out.TradeRepository;
import dev.pedrogomez.bookaf.application.port.out.TransactionRunner;
import dev.pedrogomez.bookaf.domain.book.Level;
import dev.pedrogomez.bookaf.domain.book.MarketHaltedException;
import dev.pedrogomez.bookaf.domain.book.OrderBook;
import dev.pedrogomez.bookaf.domain.breaker.MarketStatus;
import dev.pedrogomez.bookaf.domain.ledger.JournalEntry;
import dev.pedrogomez.bookaf.domain.order.OrderType;
import dev.pedrogomez.bookaf.domain.order.Side;
import dev.pedrogomez.bookaf.domain.order.TimeInForce;
import dev.pedrogomez.bookaf.domain.shared.AccountId;
import dev.pedrogomez.bookaf.domain.shared.DomainException;
import dev.pedrogomez.bookaf.domain.shared.OrderId;
import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Quantity;
import dev.pedrogomez.bookaf.domain.shared.Ticker;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.atomic.AtomicLong;

/** Acciones de caos de la demo: flash crash, ráfagas, interruptor de market makers y reset. */
public final class ChaosService implements ManageChaosUseCase {

    public static final int MAX_BURST = 500;
    /** Tamaño de la orden de respaldo (stub quote) de MM-2 en el flash crash. */
    public static final long STUB_QUANTITY = 5_000;
    /** Tamaño de cada peldaño de la escalera de respaldo de MM-2 (dentro de la banda LULD). */
    public static final long STEP_QUANTITY = 200;
    /** Peldaños de la escalera, como caída sobre el último precio; solo se usan los menores que la caída pedida. */
    public static final List<BigDecimal> STEP_DROPS = List.of(new BigDecimal("0.03"), new BigDecimal("0.06"), new BigDecimal("0.09"));
    private static final long BURST_SEED = 20_260_101L;
    private static final List<AccountId> BURST_ACCOUNTS = List.of(DemoSeed.DEMO_2, DemoSeed.DEMO_3);

    private final SubmitOrderUseCase orders;
    private final CancelOrderUseCase cancels;
    private final OrderBookRepository books;
    private final AccountRepository accounts;
    private final LedgerRepository ledger;
    private final TradeRepository trades;
    private final IdempotencyStore idempotency;
    private final MarketDataFeed feed;
    private final EventPublisher events;
    private final TransactionRunner tx;
    private final ClockPort clock;
    private final Sequencer sequencer;
    private final DemoSeed seed;
    private final AtomicLong bursts = new AtomicLong();

    public ChaosService(SubmitOrderUseCase orders, CancelOrderUseCase cancels, OrderBookRepository books, AccountRepository accounts,
                        LedgerRepository ledger, TradeRepository trades, IdempotencyStore idempotency,
                        MarketDataFeed feed, EventPublisher events, TransactionRunner tx, ClockPort clock,
                        Sequencer sequencer, DemoSeed seed) {
        this.orders = Objects.requireNonNull(orders, "orders");
        this.cancels = Objects.requireNonNull(cancels, "cancels");
        this.books = Objects.requireNonNull(books, "books");
        this.accounts = Objects.requireNonNull(accounts, "accounts");
        this.ledger = Objects.requireNonNull(ledger, "ledger");
        this.trades = Objects.requireNonNull(trades, "trades");
        this.idempotency = Objects.requireNonNull(idempotency, "idempotency");
        this.feed = Objects.requireNonNull(feed, "feed");
        this.events = Objects.requireNonNull(events, "events");
        this.tx = Objects.requireNonNull(tx, "tx");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.sequencer = Objects.requireNonNull(sequencer, "sequencer");
        this.seed = Objects.requireNonNull(seed, "seed");
    }

    /**
     * Flash crash con <i>stub quotes</i> en escalera, como el 6 de mayo de 2010:
     * <ol>
     *   <li>MM-2 deja bids de respaldo de {@value #STEP_QUANTITY} títulos a −3 %, −6 % y −9 % del último precio (solo
     *       los peldaños por encima del objetivo) y uno grande de {@value #STUB_QUANTITY} a {@code last·(1−percent)},
     *       redondeados hacia abajo al tick (el último es el «precio objetivo»).</li>
     *   <li>CHAOS-1 lanza una SELL LIMIT IOC a ese precio por toda la profundidad de bids más la de la escalera.</li>
     *   <li>El barrido consume los market makers y cae peldaño a peldaño mientras quepa en la banda LULD; cuando el
     *       siguiente maker (la stub grande, si la caída supera la banda) queda fuera, salta el halt y el resto se
     *       cancela con {@code PRICE_BAND}.</li>
     *   <li>Las stubs que sigan vivas se cancelan (cancelar se permite con el mercado detenido: no ejecuta nada).</li>
     * </ol>
     */
    @Override
    public ChaosOutcome flashCrash(Ticker ticker, BigDecimal percent) {
        Objects.requireNonNull(ticker, "ticker");
        Objects.requireNonNull(percent, "percent");
        if (percent.signum() <= 0 || percent.compareTo(BigDecimal.ONE) >= 0) {
            throw new IllegalArgumentException("El porcentaje de caída debe ser una fracción en (0, 1), p. ej. 0.15");
        }
        return sequencer.execute(() -> {
            Instant now = clock.now();
            OrderBook book = books.load(ticker);
            if (book.status(now) == MarketStatus.HALTED) {
                throw new MarketHaltedException(ticker, book.breaker().haltedUntil());
            }
            Optional<Price> last = book.lastPrice().or(book::bestBid);
            if (last.isEmpty()) {
                return publish(new ChaosOutcome("flash-crash", ticker, 0, 0, 0, false, book.lastPrice(),
                        "No hay precio de referencia en " + ticker));
            }
            Price target = Price.ofRounded(last.get().value().multiply(BigDecimal.ONE.subtract(percent)), RoundingMode.FLOOR);
            long depth = depthOf(book.snapshot(Integer.MAX_VALUE, now).bids());

            int submitted = 0;
            int rejected = 0;
            List<OrderId> stubs = new java.util.ArrayList<>();
            long stubDepth = 0;
            for (BigDecimal drop : STEP_DROPS) {
                if (drop.compareTo(percent) >= 0) {
                    continue;
                }
                Price step = Price.ofRounded(last.get().value().multiply(BigDecimal.ONE.subtract(drop)), RoundingMode.FLOOR);
                if (step.compareTo(target) <= 0) {
                    continue;
                }
                submitted++;
                Optional<OrderId> placed = placeStub(ticker, step, STEP_QUANTITY);
                if (placed.isPresent()) {
                    stubs.add(placed.get());
                    stubDepth += STEP_QUANTITY;
                } else {
                    rejected++;
                }
            }
            submitted++;
            Optional<OrderId> big = placeStub(ticker, target, STUB_QUANTITY);
            if (big.isPresent()) {
                stubs.add(big.get());
                stubDepth += STUB_QUANTITY;
            } else {
                rejected++;
            }
            long sweep = depth + stubDepth;
            if (sweep == 0) {
                return publish(new ChaosOutcome("flash-crash", ticker, submitted, rejected, 0, false,
                        book.lastPrice(), "No hay bids que barrer en " + ticker, Optional.of(target), Optional.empty()));
            }
            int tradeCount = 0;
            boolean halted = false;
            String detail;
            try {
                submitted++;
                SubmitOrderResult result = orders.submit(new SubmitOrderCommand(Optional.empty(), DemoSeed.CHAOS,
                        ticker, Side.SELL, OrderType.LIMIT, TimeInForce.IOC, Quantity.of(sweep), Optional.of(target)));
                tradeCount = result.trades().size();
                halted = result.haltTriggered();
                detail = "Venta de " + sweep + " " + ticker + " hasta " + target + ": " + tradeCount + " trades"
                        + (halted ? "; la banda LULD detuvo el mercado" : "; sin halt (la caída cabe en la banda)");
            } catch (OrderRejectedException e) {
                rejected++;
                detail = "Venta rechazada por riesgo: " + e.detail();
            } finally {
                // Solo se cancelan las stubs que siguen en el libro: las que casaron enteras ya no existen, y
                // cancelarlas lanzaría OrderNotFoundException dentro de la transacción (el corro lo vería como fallo).
                OrderBook current = books.load(ticker);
                stubs.stream()
                        .filter(id -> current.find(id).map(o -> o.status().isActive()).orElse(false))
                        .forEach(id -> cancelQuietly(DemoSeed.MM_2, id));
            }
            OrderBook after = books.load(ticker);
            Instant end = clock.now();
            Optional<Instant> haltedUntil = after.status(end) == MarketStatus.HALTED
                    ? after.breaker().haltedUntil() : Optional.empty();
            return publish(new ChaosOutcome("flash-crash", ticker, submitted, rejected, tradeCount, halted,
                    after.lastPrice(), detail, Optional.of(target), haltedUntil));
        });
    }

    /** Bid de respaldo de MM-2; vacío si el riesgo lo rechaza o si casó entero al entrar. */
    private Optional<OrderId> placeStub(Ticker ticker, Price price, long quantity) {
        try {
            SubmitOrderResult result = orders.submit(SubmitOrderCommand.limit(DemoSeed.MM_2, ticker, Side.BUY,
                    Quantity.of(quantity), price, TimeInForce.GTC));
            return result.order().status().isActive() ? Optional.of(result.order().id()) : Optional.empty();
        } catch (OrderRejectedException e) {
            return Optional.empty();
        }
    }

    private void cancelQuietly(AccountId account, OrderId orderId) {
        try {
            cancels.cancel(account, orderId);
        } catch (DomainException e) {
            // La stub ya se ejecutó entera: no queda nada que cancelar.
        }
    }

    /**
     * {@code count} órdenes pseudoaleatorias (semilla fija por ráfaga) a ±0,5 % del punto medio, desde DEMO-2 y DEMO-3.
     * Mezcla: 60 % LIMIT GTC, 20 % IOC, 10 % MARKET y 10 % FOK. Si el mercado se detiene, la ráfaga se corta.
     */
    @Override
    public ChaosOutcome burst(Ticker ticker, int count) {
        Objects.requireNonNull(ticker, "ticker");
        if (count < 1 || count > MAX_BURST) {
            throw new IllegalArgumentException("La ráfaga debe tener entre 1 y " + MAX_BURST + " órdenes");
        }
        return sequencer.execute(() -> {
            Random random = new Random(BURST_SEED + bursts.getAndIncrement());
            int submitted = 0;
            int rejected = 0;
            int tradeCount = 0;
            boolean halted = false;
            for (int i = 0; i < count && !halted; i++) {
                OrderBook book = books.load(ticker);
                Optional<Price> mid = book.mid().or(book::lastPrice);
                if (mid.isEmpty()) {
                    break;
                }
                SubmitOrderCommand command = randomOrder(random, ticker, mid.get());
                submitted++;
                try {
                    SubmitOrderResult result = orders.submit(command);
                    tradeCount += result.trades().size();
                    halted = result.haltTriggered();
                } catch (MarketHaltedException e) {
                    rejected++;
                    halted = true;
                } catch (DomainException e) {
                    rejected++;
                }
            }
            Optional<Price> last = books.load(ticker).lastPrice();
            String detail = submitted + " órdenes en " + ticker + ", " + rejected + " rechazadas, " + tradeCount + " trades";
            return publish(new ChaosOutcome("burst", ticker, submitted, rejected, tradeCount, halted, last, detail));
        });
    }

    private static SubmitOrderCommand randomOrder(Random random, Ticker ticker, Price mid) {
        AccountId account = BURST_ACCOUNTS.get(random.nextInt(BURST_ACCOUNTS.size()));
        Side side = random.nextBoolean() ? Side.BUY : Side.SELL;
        Quantity quantity = Quantity.of(1 + random.nextInt(20));
        int roll = random.nextInt(10);
        if (roll == 8) {
            return new SubmitOrderCommand(Optional.empty(), account, ticker, side, OrderType.MARKET, TimeInForce.IOC,
                    quantity, Optional.empty());
        }
        TimeInForce tif = roll < 6 ? TimeInForce.GTC : roll < 8 ? TimeInForce.IOC : TimeInForce.FOK;
        BigDecimal offset = BigDecimal.valueOf(random.nextInt(101) - 50L, 4); // ±0,0050
        Price price = Price.ofRounded(mid.value().multiply(BigDecimal.ONE.add(offset)), RoundingMode.HALF_EVEN);
        return new SubmitOrderCommand(Optional.empty(), account, ticker, side, OrderType.LIMIT, tif, quantity,
                Optional.of(price));
    }

    @Override
    public void setMarketMakers(boolean enabled) {
        feed.setLiquidityEnabled(enabled);
    }

    @Override
    public boolean marketMakersEnabled() {
        return feed.liquidityEnabled();
    }

    /** Vacía repositorios, re-siembra cuentas y libros (§4) y pide al feed el libro inicial. */
    @Override
    public void resetDemo() {
        sequencer.run(() -> {
            tx.inTransaction(() -> {
                Instant now = clock.now();
                books.resetAll(seed.openingPrices());
                trades.reset();
                idempotency.reset();
                ledger.reset();
                accounts.reset();
                List<JournalEntry> entries = seed.seed(accounts, ledger);
                events.publish(EventEnvelopes.demoReset(seed.accounts().size(), entries.size(), now));
                for (Ticker ticker : books.tickers()) {
                    events.publish(EventEnvelopes.bookChanged(books.load(ticker).snapshot(10, now), now));
                }
                return null;
            });
            feed.reseed();
        });
    }

    private ChaosOutcome publish(ChaosOutcome outcome) {
        tx.inTransaction(() -> {
            events.publish(EventEnvelopes.chaosApplied(outcome, clock.now()));
            return null;
        });
        return outcome;
    }

    static long depthOf(List<Level> levels) {
        return levels.stream().mapToLong(l -> l.total().units()).sum();
    }
}
