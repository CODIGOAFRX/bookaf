package dev.pedrogomez.bookaf.application.service;

import dev.pedrogomez.bookaf.application.fakes.FakeWorld;
import dev.pedrogomez.bookaf.application.port.in.EventEnvelope;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderCommand;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderResult;
import dev.pedrogomez.bookaf.domain.account.Account;
import dev.pedrogomez.bookaf.domain.order.CancelReason;
import dev.pedrogomez.bookaf.domain.order.OrderStatus;
import dev.pedrogomez.bookaf.domain.order.Side;
import dev.pedrogomez.bookaf.domain.order.TimeInForce;
import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Quantity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static dev.pedrogomez.bookaf.application.service.DemoSeed.BKAF;
import static dev.pedrogomez.bookaf.application.service.DemoSeed.DEMO_2;
import static dev.pedrogomez.bookaf.application.service.DemoSeed.USER;
import static org.assertj.core.api.Assertions.assertThat;

class SelfTradePreventionServiceTest {

    @Test
    @DisplayName("STP: la orden propia en reposo se cancela, libera su reserva y se publica order.cancelled")
    void selfTradeReleasesReservation() {
        FakeWorld world = FakeWorld.seeded();
        SubmitOrderResult own = world.orders.submit(SubmitOrderCommand.limit(USER, BKAF, Side.SELL, Quantity.of(5),
                Price.of("100.00"), TimeInForce.GTC));
        world.orders.submit(SubmitOrderCommand.limit(DEMO_2, BKAF, Side.SELL, Quantity.of(5), Price.of("100.10"),
                TimeInForce.GTC));
        world.events.clear();

        SubmitOrderResult buy = world.orders.submit(SubmitOrderCommand.limit(USER, BKAF, Side.BUY, Quantity.of(5),
                Price.of("100.10"), TimeInForce.GTC));

        assertThat(buy.order().status()).isEqualTo(OrderStatus.FILLED);
        assertThat(buy.trades()).singleElement().satisfies(t -> assertThat(t.sellAccount()).isEqualTo(DEMO_2));
        assertThat(world.queries.order(own.order().id())).hasValueSatisfying(o -> {
            assertThat(o.status()).isEqualTo(OrderStatus.CANCELLED);
            assertThat(o.cancelReason()).contains(CancelReason.SELF_TRADE_PREVENTION);
        });
        Account user = world.accounts.find(USER).orElseThrow();
        assertThat(user.reservations()).isEmpty();
        assertThat(user.availableShares(BKAF)).isEqualTo(505);
        assertThat(world.events.delivered()).filteredOn(e -> e.type().equals(EventEnvelope.ORDER_CANCELLED))
                .singleElement().satisfies(e -> {
                    assertThat(e.payload()).containsEntry("orderId", own.order().id().value());
                    assertThat(e.payload()).containsEntry("reason", "SELF_TRADE_PREVENTION");
                });
        assertThat(world.queries.integrity().ok()).isTrue();
    }
}
