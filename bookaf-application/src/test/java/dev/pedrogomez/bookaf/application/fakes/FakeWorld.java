package dev.pedrogomez.bookaf.application.fakes;

import dev.pedrogomez.bookaf.application.service.ChaosService;
import dev.pedrogomez.bookaf.application.service.DemoSeed;
import dev.pedrogomez.bookaf.application.service.EventHub;
import dev.pedrogomez.bookaf.application.service.OrderService;
import dev.pedrogomez.bookaf.application.service.QueryService;
import dev.pedrogomez.bookaf.application.service.MarketHousekeepingService;
import dev.pedrogomez.bookaf.application.service.ReplayService;
import dev.pedrogomez.bookaf.application.service.Sequencer;
import dev.pedrogomez.bookaf.application.service.TradingConfig;

/** Todos los dobles y los servicios de aplicación cableados entre sí, como haría bootstrap. */
public final class FakeWorld {

    public final FakeClock clock = new FakeClock();
    public final FakeSequencePort sequences = new FakeSequencePort();
    public final FakeOrderBookRepository books = new FakeOrderBookRepository();
    public final FakeAccountRepository accounts = new FakeAccountRepository();
    public final FakeLedgerRepository ledger = new FakeLedgerRepository(clock);
    public final FakeTradeRepository trades = new FakeTradeRepository();
    public final FakeIdempotencyStore idempotency = new FakeIdempotencyStore();
    public final EventHub hub = new EventHub();
    public final FakeEventPublisher events = new FakeEventPublisher(hub);
    public final FakeMarketDataFeed feed = new FakeMarketDataFeed();
    public final FakeTransactionRunner tx =
            new FakeTransactionRunner(books, accounts, ledger, trades, idempotency, events);
    public final Sequencer sequencer = new Sequencer();
    public final DemoSeed seed = new DemoSeed();

    public final OrderService orders = new OrderService(books, accounts, ledger, trades, idempotency, sequences, tx,
            events, clock, sequencer, TradingConfig.DEFAULT);
    public final QueryService queries = new QueryService(books, accounts, ledger, trades, clock);
    public final ChaosService chaos = new ChaosService(orders, orders, books, accounts, ledger, trades, idempotency, feed,
            events, tx, clock, sequencer, seed);
    public final ReplayService replay = new ReplayService(orders);
    public final MarketHousekeepingService housekeeping = new MarketHousekeepingService(books, tx, events, clock,
            sequencer, TradingConfig.DEFAULT);

    /** Mundo sembrado con la demo (§4) y los libros vacíos a precio de apertura. */
    public static FakeWorld seeded() {
        FakeWorld world = new FakeWorld();
        world.chaos.resetDemo();
        world.events.clear();
        return world;
    }
}
