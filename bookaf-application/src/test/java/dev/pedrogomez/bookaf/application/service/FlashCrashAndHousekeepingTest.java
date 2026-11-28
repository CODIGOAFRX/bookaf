package dev.pedrogomez.bookaf.application.service;

import dev.pedrogomez.bookaf.application.fakes.FakeWorld;
import dev.pedrogomez.bookaf.application.port.in.ChaosOutcome;
import dev.pedrogomez.bookaf.application.port.in.EventEnvelope;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderCommand;
import dev.pedrogomez.bookaf.domain.book.BookSnapshot;
import dev.pedrogomez.bookaf.domain.book.MarketHaltedException;
import dev.pedrogomez.bookaf.domain.breaker.MarketStatus;
import dev.pedrogomez.bookaf.domain.order.Side;
import dev.pedrogomez.bookaf.domain.order.TimeInForce;
import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Quantity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;

import static dev.pedrogomez.bookaf.application.service.DemoSeed.BKAF;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FlashCrashAndHousekeepingTest {

    /** El mismo libro que coloca el simulador en su reseed: 5 niveles por lado a 0,05, 5/10/15/20/25 por MM. */
    private static FakeWorld worldWithReseedBook() {
        FakeWorld world = FakeWorld.seeded();
        long[] sizes = {5, 10, 15, 20, 25};
        for (int level = 0; level < 5; level++) {
            BigDecimal step = new BigDecimal("0.05").multiply(BigDecimal.valueOf(level + 1));
            for (var mm : new dev.pedrogomez.bookaf.domain.shared.AccountId[]{DemoSeed.MM_1, DemoSeed.MM_2}) {
                world.orders.submit(SubmitOrderCommand.limit(mm, BKAF, Side.BUY, Quantity.of(sizes[level]),
                        Price.of(new BigDecimal("100.00").subtract(step)), TimeInForce.GTC));
                world.orders.submit(SubmitOrderCommand.limit(mm, BKAF, Side.SELL, Quantity.of(sizes[level]),
                        Price.of(new BigDecimal("100.00").add(step)), TimeInForce.GTC));
            }
        }
        world.events.clear();
        return world;
    }

    @Test
    @DisplayName("flash crash del 12 %: barre los bids, baja la escalera hasta −9 %, la stub queda fuera de la banda, salta el halt y la stub se cancela")
    void flashCrashWithStubQuoteHalts() {
        FakeWorld world = worldWithReseedBook();

        ChaosOutcome outcome = world.chaos.flashCrash(BKAF, new BigDecimal("0.12"));

        assertThat(outcome.haltTriggered()).isTrue();
        assertThat(outcome.targetPrice()).contains(Price.of("88.00"));
        assertThat(outcome.lastPrice()).as("cae por la escalera hasta el peldaño de −9 %").contains(Price.of("91.00"));
        assertThat(outcome.haltedUntil()).contains(world.clock.now().plusSeconds(15));
        assertThat(outcome.trades()).isEqualTo(13); // 5 niveles × 2 market makers + 3 peldaños (97, 94, 91)
        assertThat(outcome.ordersSubmitted()).isEqualTo(5); // 3 peldaños + stub + barrido
        assertThat(world.queries.recentTrades(BKAF, 20)).extracting(t -> t.price().toString())
                .contains("97.00", "94.00", "91.00");

        BookSnapshot book = world.queries.snapshot(BKAF, 10);
        assertThat(book.status()).isEqualTo(MarketStatus.HALTED);
        assertThat(book.bids()).as("la stub ya no está").isEmpty();
        assertThat(world.accounts.find(DemoSeed.MM_2).orElseThrow().reservations()).as("la stub liberó su reserva")
                .hasSize(5); // solo sus 5 asks
        assertThat(world.accounts.find(DemoSeed.CHAOS).orElseThrow().reservations()).isEmpty();
        assertThat(world.queries.integrity().ok()).isTrue();
        assertThat(world.events.delivered()).filteredOn(e -> e.type().equals(EventEnvelope.CHAOS_APPLIED))
                .singleElement().satisfies(e -> assertThat(e.payload())
                        .containsEntry("targetPrice", "88.00").containsEntry("haltTriggered", true)
                        .containsKey("haltedUntil"));
        assertThatThrownBy(() -> world.orders.submit(SubmitOrderCommand.market(DemoSeed.USER, BKAF, Side.BUY,
                Quantity.of(1)))).isInstanceOf(MarketHaltedException.class);
    }

    @Test
    @DisplayName("flash crash: solo cancela las stubs que siguen vivas (ninguna cancelación falla dentro de la transacción)")
    void flashCrashCancelsOnlyLiveStubs() {
        FakeWorld world = worldWithReseedBook();
        java.util.List<String> cancelled = new java.util.ArrayList<>();
        java.util.List<Throwable> failures = new java.util.ArrayList<>();
        dev.pedrogomez.bookaf.application.port.in.CancelOrderUseCase counting = (account, orderId) -> {
            try {
                var view = world.orders.cancel(account, orderId);
                cancelled.add(orderId.value());
                return view;
            } catch (RuntimeException e) {
                failures.add(e);
                throw e;
            }
        };
        ChaosService chaos = new ChaosService(world.orders, counting, world.books, world.accounts, world.ledger,
                world.trades, world.idempotency, world.feed, world.events, world.tx, world.clock, world.sequencer,
                world.seed);

        ChaosOutcome outcome = chaos.flashCrash(BKAF, new BigDecimal("0.12"));

        assertThat(outcome.haltTriggered()).isTrue();
        assertThat(failures).as("no se cancela ninguna stub ya ejecutada").isEmpty();
        assertThat(cancelled).as("solo la stub grande de −12 %, fuera de la banda").hasSize(1);
        assertThat(world.queries.snapshot(BKAF, 10).bids()).isEmpty();
    }

    @Test
    @DisplayName("una caída que cabe en la banda casa contra el peldaño de −3 % y la stub sin halt")
    void smallDropNoHalt() {
        FakeWorld world = worldWithReseedBook();
        ChaosOutcome outcome = world.chaos.flashCrash(BKAF, new BigDecimal("0.05"));
        assertThat(outcome.haltTriggered()).isFalse();
        assertThat(outcome.lastPrice()).contains(Price.of("95.00"));
        assertThat(world.queries.snapshot(BKAF, 10).bids()).isEmpty();
        assertThat(world.queries.integrity().ok()).isTrue();
    }

    @Test
    @DisplayName("housekeeping publica market.resumed y book.changed al vencer el cooldown, sin órdenes nuevas")
    void housekeepingPublishesResume() {
        FakeWorld world = worldWithReseedBook();
        world.chaos.flashCrash(BKAF, new BigDecimal("0.12"));
        world.events.clear();

        world.housekeeping.tick();
        assertThat(world.events.deliveredTypes()).as("aún en cooldown").isEmpty();

        world.clock.advance(Duration.ofSeconds(16));
        world.housekeeping.tick();
        assertThat(world.events.deliveredTypes())
                .containsExactly(EventEnvelope.MARKET_RESUMED, EventEnvelope.BOOK_CHANGED);
        assertThat(world.events.delivered().get(1).payload()).containsEntry("status", "OPEN");

        world.events.clear();
        world.housekeeping.tick();
        assertThat(world.events.deliveredTypes()).as("la reanudación se publica una sola vez").isEmpty();
        world.orders.submit(SubmitOrderCommand.limit(DemoSeed.USER, BKAF, Side.BUY, Quantity.of(1),
                Price.of("91.00"), TimeInForce.GTC));
        assertThat(world.events.deliveredTypes()).doesNotContain(EventEnvelope.MARKET_RESUMED);
    }
}
