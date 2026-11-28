package dev.pedrogomez.bookaf.adapter.out.marketsim;

import dev.pedrogomez.bookaf.application.fakes.FakeWorld;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderCommand;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderResult;
import dev.pedrogomez.bookaf.application.port.in.TradeView;
import dev.pedrogomez.bookaf.application.service.DemoSeed;
import dev.pedrogomez.bookaf.domain.book.BookSnapshot;
import dev.pedrogomez.bookaf.domain.book.Level;
import dev.pedrogomez.bookaf.domain.breaker.MarketStatus;
import dev.pedrogomez.bookaf.domain.order.Side;
import dev.pedrogomez.bookaf.domain.order.TimeInForce;
import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Quantity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static dev.pedrogomez.bookaf.application.service.DemoSeed.BKAF;
import static dev.pedrogomez.bookaf.application.service.DemoSeed.NOVA;
import static org.assertj.core.api.Assertions.assertThat;

class MarketMakerSimulatorTest {

    private FakeWorld world;
    private MarketMakerSimulator simulator;

    @BeforeEach
    void setUp() {
        world = FakeWorld.seeded();
        simulator = new MarketMakerSimulator(world.orders, world.orders, world.queries, world.hub,
                MarketMakerSimulator.Config.DEFAULT);
        simulator.reseed();
    }

    private BookSnapshot book(dev.pedrogomez.bookaf.domain.shared.Ticker ticker) {
        return world.queries.snapshot(ticker, 10);
    }

    private static List<String> prices(List<Level> levels) {
        return levels.stream().map(l -> l.price().toString()).toList();
    }

    private static List<Long> totals(List<Level> levels) {
        return levels.stream().map(l -> l.total().units()).toList();
    }

    @Test
    @DisplayName("reseed coloca un libro determinista: 5 niveles por lado a 0,05 con tamaños crecientes")
    void reseedPlacesDeterministicBook() {
        BookSnapshot bkaf = book(BKAF);
        assertThat(prices(bkaf.bids())).containsExactly("99.95", "99.90", "99.85", "99.80", "99.75");
        assertThat(prices(bkaf.asks())).containsExactly("100.05", "100.10", "100.15", "100.20", "100.25");
        assertThat(totals(bkaf.bids())).containsExactly(10L, 20L, 30L, 40L, 50L);
        assertThat(totals(bkaf.asks())).containsExactly(10L, 20L, 30L, 40L, 50L);
        assertThat(bkaf.asks()).allSatisfy(level -> assertThat(level.orders()).isEqualTo(2));
        assertThat(prices(book(NOVA).asks()).getFirst()).isEqualTo("42.55");

        FakeWorld other = FakeWorld.seeded();
        new MarketMakerSimulator(other.orders, other.orders, other.queries, other.hub,
                MarketMakerSimulator.Config.DEFAULT).reseed();
        assertThat(other.queries.snapshot(BKAF, 10).bids()).isEqualTo(bkaf.bids());
    }

    @Test
    @DisplayName("una MARKET de 50 barre visiblemente 3 niveles del libro inicial")
    void marketSweepsThreeLevels() {
        SubmitOrderResult result = world.orders.submit(
                SubmitOrderCommand.market(DemoSeed.USER, BKAF, Side.BUY, Quantity.of(50)));
        assertThat(result.trades().stream().map(TradeView::price).distinct())
                .containsExactly(Price.of("100.05"), Price.of("100.10"), Price.of("100.15"));
        assertThat(book(BKAF).asks().getFirst().price()).isEqualTo(Price.of("100.15"));
    }

    @Test
    @DisplayName("tras un barrido, el siguiente tick repone 5 niveles por lado sin cruzar el libro")
    void tickReplenishesLiquidity() {
        world.orders.submit(SubmitOrderCommand.market(DemoSeed.USER, BKAF, Side.BUY, Quantity.of(50)));
        simulator.tick();
        BookSnapshot bkaf = book(BKAF);
        assertThat(bkaf.bids()).hasSize(5);
        assertThat(bkaf.asks()).hasSize(5);
        assertThat(totals(bkaf.asks())).containsExactly(10L, 20L, 30L, 40L, 50L);
        assertThat(bkaf.bids().getFirst().price()).isLessThan(bkaf.asks().getFirst().price());
        BigDecimal step = bkaf.asks().get(1).price().value().subtract(bkaf.asks().get(0).price().value());
        assertThat(step).isEqualByComparingTo("0.05");
        // El precio justo se ha movido hacia el último precio negociado (100.15).
        assertThat(simulator.fairPrice(BKAF)).hasValueSatisfying(fair ->
                assertThat(fair.value()).isGreaterThan(new BigDecimal("100.00")));
    }

    @Test
    @DisplayName("muchos ticks mantienen siempre 5 niveles por lado y 20 cotizaciones vivas por ticker")
    void manyTicksStayStable() {
        for (int i = 0; i < 50; i++) {
            simulator.tick();
            world.clock.advance(java.time.Duration.ofMillis(400));
        }
        BookSnapshot bkaf = book(BKAF);
        assertThat(bkaf.bids()).hasSize(5);
        assertThat(bkaf.asks()).hasSize(5);
        assertThat(simulator.restingQuotes().get(BKAF)).hasSize(20);
        assertThat(world.queries.integrity().ok()).isTrue();
    }

    @Test
    @DisplayName("con el mercado detenido no envía ni cancela órdenes en ese ticker")
    void doesNotQuoteWhileHalted() {
        // CHAOS-1 (sin fat-finger) deja un bid lejano y luego lo golpea: la banda LULD dispara el halt.
        world.orders.submit(SubmitOrderCommand.limit(DemoSeed.CHAOS, BKAF, Side.SELL, Quantity.of(150),
                Price.of("99.75"), TimeInForce.IOC));
        world.orders.submit(SubmitOrderCommand.limit(DemoSeed.CHAOS, BKAF, Side.BUY, Quantity.of(5),
                Price.of("80.00"), TimeInForce.GTC));
        SubmitOrderResult crash = world.orders.submit(SubmitOrderCommand.limit(DemoSeed.CHAOS, BKAF, Side.SELL,
                Quantity.of(5), Price.of("79.00"), TimeInForce.IOC));
        assertThat(crash.haltTriggered()).isTrue();
        BookSnapshot before = book(BKAF);
        assertThat(before.status()).isEqualTo(MarketStatus.HALTED);
        List<MarketMakerSimulator.Quote> quotesBefore = simulator.restingQuotes().get(BKAF);

        simulator.tick();

        assertThat(book(BKAF).asks()).isEqualTo(before.asks());
        assertThat(book(BKAF).bids()).isEqualTo(before.bids());
        assertThat(simulator.restingQuotes().get(BKAF)).isEqualTo(quotesBefore);
    }

    @Test
    @DisplayName("al desactivar la liquidez retira sus órdenes y deja de cotizar; al reactivarla vuelve")
    void liquidityToggle() {
        simulator.setLiquidityEnabled(false);
        assertThat(simulator.liquidityEnabled()).isFalse();
        assertThat(book(BKAF).bids()).isEmpty();
        assertThat(book(BKAF).asks()).isEmpty();
        simulator.tick();
        assertThat(book(NOVA).asks()).isEmpty();

        simulator.setLiquidityEnabled(true);
        simulator.tick();
        assertThat(book(BKAF).asks()).hasSize(5);
        assertThat(book(BKAF).bids()).hasSize(5);
    }

    @Test
    @DisplayName("con el libro del reseed, flashCrash(BKAF, 0.12) dispara el halt gracias a la stub quote")
    void flashCrashOnReseedBookHalts() {
        dev.pedrogomez.bookaf.application.port.in.ChaosOutcome outcome =
                world.chaos.flashCrash(BKAF, new BigDecimal("0.12"));
        assertThat(outcome.haltTriggered()).isTrue();
        assertThat(outcome.targetPrice()).contains(Price.of("88.00"));
        assertThat(outcome.lastPrice()).as("la caída se ve: ≈ −9 %").contains(Price.of("91.00"));
        assertThat(book(BKAF).status()).isEqualTo(MarketStatus.HALTED);
        assertThat(world.queries.integrity().ok()).isTrue();
        // Durante el halt el simulador no toca BKAF; las demás siguen cotizando.
        simulator.tick();
        assertThat(book(BKAF).bids()).isEmpty();
        assertThat(book(NOVA).bids()).hasSize(5);
    }

    @Test
    @DisplayName("al recotizar coloca antes de cancelar: ningún book.changed intermedio deja un lado vacío")
    void requoteNeverEmptiesASide() {
        world.orders.submit(SubmitOrderCommand.market(DemoSeed.USER, BKAF, Side.BUY, Quantity.of(10)));
        List<dev.pedrogomez.bookaf.application.port.in.EventEnvelope> seen = new java.util.concurrent.CopyOnWriteArrayList<>();
        var subscription = world.hub.subscribe(seen::add);
        for (int i = 0; i < 30; i++) {
            simulator.tick();
        }
        subscription.close();
        var snapshots = seen.stream()
                .filter(e -> e.type().equals(dev.pedrogomez.bookaf.application.port.in.EventEnvelope.BOOK_CHANGED))
                .filter(e -> "BKAF".equals(e.payload().get("ticker")))
                .toList();
        assertThat(snapshots).as("hubo recotizaciones").isNotEmpty();
        assertThat(snapshots).allSatisfy(e -> {
            assertThat((List<?>) e.payload().get("bids")).as("bids intermedios").isNotEmpty();
            assertThat((List<?>) e.payload().get("asks")).as("asks intermedios").isNotEmpty();
        });
    }

    @Test
    @DisplayName("start y stop son idempotentes")
    void startStop() {
        simulator.start();
        simulator.start();
        assertThat(simulator.isRunning()).isTrue();
        simulator.stop();
        simulator.stop();
        assertThat(simulator.isRunning()).isFalse();
        simulator.close();
    }
}
