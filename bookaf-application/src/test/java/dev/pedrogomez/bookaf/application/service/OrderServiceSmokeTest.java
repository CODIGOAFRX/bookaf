package dev.pedrogomez.bookaf.application.service;

import dev.pedrogomez.bookaf.application.fakes.FakeWorld;
import dev.pedrogomez.bookaf.application.port.in.ChaosOutcome;
import dev.pedrogomez.bookaf.application.port.in.EventEnvelope;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderCommand;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderResult;
import dev.pedrogomez.bookaf.domain.account.Account;
import dev.pedrogomez.bookaf.domain.book.BookSnapshot;
import dev.pedrogomez.bookaf.domain.book.MarketHaltedException;
import dev.pedrogomez.bookaf.domain.breaker.MarketStatus;
import dev.pedrogomez.bookaf.domain.ledger.IntegrityReport;
import dev.pedrogomez.bookaf.domain.order.OrderStatus;
import dev.pedrogomez.bookaf.domain.order.Side;
import dev.pedrogomez.bookaf.domain.order.TimeInForce;
import dev.pedrogomez.bookaf.domain.shared.Money;
import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Quantity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static dev.pedrogomez.bookaf.application.service.DemoSeed.BKAF;
import static dev.pedrogomez.bookaf.application.service.DemoSeed.DEMO_2;
import static dev.pedrogomez.bookaf.application.service.DemoSeed.HOUSE;
import static dev.pedrogomez.bookaf.application.service.DemoSeed.USER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Humo del cableado: semilla → LIMIT que descansa → MARKET que casa → ledger íntegro. */
class OrderServiceSmokeTest {

    @Test
    @DisplayName("semilla, LIMIT en reposo, MARKET que casa y ledger íntegro")
    void seedRestMatchAndAudit() {
        FakeWorld world = FakeWorld.seeded();
        List<EventEnvelope> streamed = new ArrayList<>();
        world.hub.subscribe(streamed::add);

        IntegrityReport afterSeed = world.queries.integrity();
        assertThat(afterSeed.ok()).isTrue();
        assertThat(afterSeed.entries()).isEqualTo(6);
        assertThat(world.queries.tickers()).hasSize(3);

        SubmitOrderResult resting = world.orders.submit(SubmitOrderCommand.limit(DEMO_2, BKAF, Side.SELL,
                Quantity.of(10), Price.of("100.50"), TimeInForce.GTC));
        assertThat(resting.order().status()).isEqualTo(OrderStatus.NEW);
        assertThat(resting.trades()).isEmpty();
        BookSnapshot book = world.queries.snapshot(BKAF, 10);
        assertThat(book.asks()).hasSize(1);
        assertThat(book.asks().getFirst().price()).isEqualTo(Price.of("100.50"));

        SubmitOrderResult market = world.orders.submit(SubmitOrderCommand.market(USER, BKAF, Side.BUY, Quantity.of(4)));
        assertThat(market.order().status()).isEqualTo(OrderStatus.FILLED);
        assertThat(market.trades()).singleElement().satisfies(t -> {
            assertThat(t.price()).isEqualTo(Price.of("100.50"));
            assertThat(t.quantity()).isEqualTo(Quantity.of(4));
            assertThat(t.buyAccount()).isEqualTo(USER);
            assertThat(t.sellAccount()).isEqualTo(DEMO_2);
        });

        IntegrityReport audit = world.queries.integrity();
        assertThat(audit.ok()).isTrue();
        assertThat(audit.entries()).isEqualTo(7);

        // 4 × 100,50 = 402,00; comisión 0,20 por parte.
        Account buyer = world.accounts.find(USER).orElseThrow();
        Account seller = world.accounts.find(DEMO_2).orElseThrow();
        Account house = world.accounts.find(HOUSE).orElseThrow();
        assertThat(buyer.cash()).isEqualTo(Money.of("99597.80"));
        assertThat(buyer.position(BKAF)).isEqualTo(504);
        assertThat(buyer.reservations()).isEmpty();
        assertThat(seller.cash()).isEqualTo(Money.of("100401.80"));
        assertThat(seller.position(BKAF)).isEqualTo(496);
        assertThat(seller.availableShares(BKAF)).isEqualTo(490);
        assertThat(house.cash()).isEqualTo(Money.of("0.40"));

        assertThat(world.queries.snapshot(BKAF, 10).asks().getFirst().total()).isEqualTo(Quantity.of(6));
        assertThat(world.queries.recentTrades(BKAF, 10)).hasSize(1);
        assertThat(world.queries.order(market.order().id())).isPresent();
        assertThat(streamed).extracting(EventEnvelope::type)
                .contains(EventEnvelope.ORDER_ACCEPTED, EventEnvelope.TRADE_EXECUTED, EventEnvelope.LEDGER_POSTED,
                        EventEnvelope.BOOK_CHANGED);
    }

    @Test
    @DisplayName("flash crash: la banda LULD corta el barrido en −10 % y detiene el mercado")
    void flashCrashTripsBreaker() {
        FakeWorld world = FakeWorld.seeded();
        for (int step = 0; step <= 15; step++) {
            Price price = Price.of(BigDecimal.valueOf(100 - step).setScale(2));
            world.orders.submit(SubmitOrderCommand.limit(DemoSeed.MM_1, BKAF, Side.BUY, Quantity.of(10), price,
                    TimeInForce.GTC));
        }

        ChaosOutcome outcome = world.chaos.flashCrash(BKAF, new BigDecimal("0.15"));

        assertThat(outcome.haltTriggered()).isTrue();
        assertThat(outcome.trades()).isEqualTo(14); // de 100,00 a 90,00, más los peldaños de 97, 94 y 91
        BookSnapshot book = world.queries.snapshot(BKAF, 20);
        assertThat(book.status()).isEqualTo(MarketStatus.HALTED);
        assertThat(book.bids().getFirst().price()).isEqualTo(Price.of("89.00"));
        assertThat(book.asks()).isEmpty();
        assertThat(world.queries.integrity().ok()).isTrue();
        assertThat(world.events.deliveredTypes()).contains(EventEnvelope.MARKET_HALTED, EventEnvelope.CHAOS_APPLIED);
        assertThat(world.accounts.find(DemoSeed.CHAOS).orElseThrow().reservations()).isEmpty();

        assertThatThrownBy(() -> world.orders.submit(
                        SubmitOrderCommand.market(USER, BKAF, Side.BUY, Quantity.of(1))))
                .isInstanceOf(MarketHaltedException.class);

        world.clock.advance(Duration.ofSeconds(15));
        assertThat(world.queries.snapshot(BKAF, 1).status()).isEqualTo(MarketStatus.OPEN);
    }
}
