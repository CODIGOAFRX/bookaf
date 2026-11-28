package dev.pedrogomez.bookaf.adapter.out.memory;

import dev.pedrogomez.bookaf.application.port.in.EventEnvelope;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderCommand;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderResult;
import dev.pedrogomez.bookaf.application.service.ChaosService;
import dev.pedrogomez.bookaf.application.service.DemoSeed;
import dev.pedrogomez.bookaf.application.service.EventHub;
import dev.pedrogomez.bookaf.application.service.OrderService;
import dev.pedrogomez.bookaf.application.service.QueryService;
import dev.pedrogomez.bookaf.application.service.Sequencer;
import dev.pedrogomez.bookaf.application.service.TradingConfig;
import dev.pedrogomez.bookaf.application.port.out.MarketDataFeed;
import dev.pedrogomez.bookaf.domain.order.Side;
import dev.pedrogomez.bookaf.domain.order.TimeInForce;
import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Quantity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static dev.pedrogomez.bookaf.application.contract.ContractFixtures.ALICE;
import static dev.pedrogomez.bookaf.application.contract.ContractFixtures.account;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InMemoryTransactionsTest {

    private static EventEnvelope event(String id) {
        return new EventEnvelope(id, EventEnvelope.CHAOS_APPLIED, Instant.parse("2026-11-28T09:00:00Z"), Map.of());
    }

    @Test
    @DisplayName("los eventos se entregan tras el commit y se descartan si la transacción falla")
    void eventsAfterCommitOnly() {
        InMemoryTransactionRunner tx = new InMemoryTransactionRunner();
        List<String> delivered = new CopyOnWriteArrayList<>();
        InMemoryEventPublisher publisher = new InMemoryEventPublisher(tx, e -> delivered.add(e.id()));

        tx.inTransaction(() -> {
            publisher.publish(event("a"));
            publisher.publish(event("b"));
            assertThat(delivered).isEmpty();
            return null;
        });
        assertThat(delivered).containsExactly("a", "b");

        assertThatThrownBy(() -> tx.inTransaction(() -> {
            publisher.publish(event("c"));
            throw new IllegalStateException("fallo");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(delivered).containsExactly("a", "b");

        publisher.publish(event("d"));
        assertThat(delivered).containsExactly("a", "b", "d");
    }

    @Test
    @DisplayName("otro hilo no ve las escrituras de una transacción sin confirmar")
    void noDirtyReads() throws Exception {
        InMemoryTransactionRunner tx = new InMemoryTransactionRunner();
        InMemoryAccountRepository accounts = new InMemoryAccountRepository(tx);
        CountDownLatch written = new CountDownLatch(1);
        CountDownLatch checked = new CountDownLatch(1);
        AtomicReference<Boolean> seenFromOtherThread = new AtomicReference<>();

        Thread writer = new Thread(() -> tx.inTransaction(() -> {
            accounts.save(account(ALICE, "10.00"));
            written.countDown();
            await(checked);
            return null;
        }));
        writer.start();
        await(written);
        seenFromOtherThread.set(accounts.find(ALICE).isPresent());
        checked.countDown();
        writer.join(5_000);

        assertThat(seenFromOtherThread.get()).isFalse();
        assertThat(accounts.find(ALICE)).isPresent();
    }

    @Test
    @DisplayName("los servicios de aplicación funcionan cableados contra la memoria: reset, casado y diario íntegro")
    void wiredWorld() {
        InMemoryTransactionRunner tx = new InMemoryTransactionRunner();
        SystemClock clock = new SystemClock();
        InMemoryOrderBookRepository books = new InMemoryOrderBookRepository(tx);
        InMemoryAccountRepository accounts = new InMemoryAccountRepository(tx);
        InMemoryLedgerRepository ledger = new InMemoryLedgerRepository(tx, clock);
        InMemoryTradeRepository trades = new InMemoryTradeRepository(tx);
        InMemoryIdempotencyStore idempotency = new InMemoryIdempotencyStore(tx);
        EventHub hub = new EventHub();
        List<String> types = new CopyOnWriteArrayList<>();
        hub.subscribe(e -> types.add(e.type()));
        InMemoryEventPublisher events = new InMemoryEventPublisher(tx, hub);
        Sequencer sequencer = new Sequencer();
        OrderService orders = new OrderService(books, accounts, ledger, trades, idempotency,
                new InMemorySequencePort(), tx, events, clock, sequencer, TradingConfig.DEFAULT);
        MarketDataFeed feed = new MarketDataFeed() {
            @Override
            public void setLiquidityEnabled(boolean enabled) {
            }

            @Override
            public boolean liquidityEnabled() {
                return false;
            }

            @Override
            public void reseed() {
            }
        };
        ChaosService chaos = new ChaosService(orders, orders, books, accounts, ledger, trades, idempotency, feed, events, tx,
                clock, sequencer, new DemoSeed());
        QueryService queries = new QueryService(books, accounts, ledger, trades, clock);

        chaos.resetDemo();
        assertThat(types).contains(EventEnvelope.DEMO_RESET);
        assertThat(queries.integrity().ok()).isTrue();

        orders.submit(SubmitOrderCommand.limit(DemoSeed.MM_1, DemoSeed.BKAF, Side.SELL, Quantity.of(10),
                Price.of("100.05"), TimeInForce.GTC));
        SubmitOrderCommand buy = SubmitOrderCommand.market(DemoSeed.USER, DemoSeed.BKAF, Side.BUY, Quantity.of(4))
                .withIdempotencyKey("k-1");
        SubmitOrderResult first = orders.submit(buy);
        SubmitOrderResult replay = orders.submit(buy);

        assertThat(first.trades()).hasSize(1);
        assertThat(replay.replayed()).isTrue();
        assertThat(queries.recentTrades(DemoSeed.BKAF, 10)).hasSize(1);
        assertThat(queries.snapshot(DemoSeed.BKAF, 5).asks().getFirst().total()).isEqualTo(Quantity.of(6));
        assertThat(queries.integrity().ok()).isTrue();
        assertThat(types).contains(EventEnvelope.TRADE_EXECUTED, EventEnvelope.LEDGER_POSTED,
                EventEnvelope.BOOK_CHANGED);
    }

    private static void await(CountDownLatch latch) {
        try {
            assertThat(latch.await(5, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
