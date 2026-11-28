package dev.pedrogomez.bookaf.domain.order;

import dev.pedrogomez.bookaf.domain.Fixtures;
import dev.pedrogomez.bookaf.domain.shared.OrderId;
import dev.pedrogomez.bookaf.domain.shared.Quantity;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static dev.pedrogomez.bookaf.domain.Fixtures.ALICE;
import static dev.pedrogomez.bookaf.domain.Fixtures.BKAF;
import static dev.pedrogomez.bookaf.domain.Fixtures.T0;
import static dev.pedrogomez.bookaf.domain.Fixtures.px;
import static dev.pedrogomez.bookaf.domain.Fixtures.q;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderTest {

    private final Fixtures f = new Fixtures();

    @Test
    void fillMantieneLaConservacionYCambiaElEstado() {
        Order order = f.buy("100.00", 10);
        order.fill(q(4));
        assertThat(order.status()).isEqualTo(OrderStatus.PARTIALLY_FILLED);
        assertThat(order.filled().plus(order.remaining())).isEqualTo(order.original());
        order.fill(q(6));
        assertThat(order.status()).isEqualTo(OrderStatus.FILLED);
        assertThat(order.remaining()).isEqualTo(Quantity.zero());
        assertThat(order.isActive()).isFalse();
    }

    @Test
    void noSePuedeEjecutarDeMasNiTrasTerminar() {
        Order order = f.buy("100.00", 3);
        assertThatThrownBy(() -> order.fill(q(4))).isInstanceOf(InvalidOrderException.class);
        assertThatThrownBy(() -> order.fill(Quantity.zero())).isInstanceOf(InvalidOrderException.class);
        order.cancel(CancelReason.USER);
        assertThatThrownBy(() -> order.fill(q(1))).isInstanceOf(InvalidOrderException.class);
        assertThatThrownBy(() -> order.cancel(CancelReason.USER)).isInstanceOf(InvalidOrderException.class);
        assertThat(order.cancelReason()).contains(CancelReason.USER);
    }

    @Test
    void validaCoherenciaDeTipoPrecioYTif() {
        assertThatThrownBy(() -> Order.market(OrderId.of("O-1"), ALICE, BKAF, Side.BUY, q(1), TimeInForce.GTC, 1, T0))
                .isInstanceOf(InvalidOrderException.class);
        assertThatThrownBy(() -> Order.rehydrate(OrderId.of("O-1"), ALICE, BKAF, Side.BUY, OrderType.LIMIT,
                TimeInForce.GTC, Optional.empty(), q(1), Quantity.zero(), OrderStatus.NEW, Optional.empty(), 1, T0))
                .isInstanceOf(InvalidOrderException.class);
        assertThatThrownBy(() -> Order.rehydrate(OrderId.of("O-1"), ALICE, BKAF, Side.BUY, OrderType.MARKET,
                TimeInForce.IOC, Optional.of(px("1.00")), q(1), Quantity.zero(), OrderStatus.NEW, Optional.empty(), 1, T0))
                .isInstanceOf(InvalidOrderException.class);
        assertThatThrownBy(() -> Order.rehydrate(OrderId.of("O-1"), ALICE, BKAF, Side.BUY, OrderType.LIMIT,
                TimeInForce.GTC, Optional.of(px("1.00")), q(1), q(2), OrderStatus.NEW, Optional.empty(), 1, T0))
                .isInstanceOf(InvalidOrderException.class);
        assertThat(Order.market(OrderId.of("O-2"), ALICE, BKAF, Side.SELL, q(1), TimeInForce.FOK, 2, T0).tif())
                .isEqualTo(TimeInForce.FOK);
    }

    @Test
    void rechazoSoloSiEsNuevaSinEjecuciones() {
        Order nueva = f.buy("100.00", 3);
        nueva.reject();
        assertThat(nueva.status()).isEqualTo(OrderStatus.REJECTED);
        Order parcial = f.buy("100.00", 3);
        parcial.fill(q(1));
        assertThatThrownBy(parcial::reject).isInstanceOf(InvalidOrderException.class);
    }

    @Test
    void aceptaPrecioSegunLado() {
        assertThat(f.buy("100.00", 1).acceptsPrice(px("100.00"))).isTrue();
        assertThat(f.buy("100.00", 1).acceptsPrice(px("100.01"))).isFalse();
        assertThat(f.sell("100.00", 1).acceptsPrice(px("99.99"))).isFalse();
        assertThat(f.market(ALICE, Side.BUY, 1).acceptsPrice(px("9999.00"))).isTrue();
    }
}
