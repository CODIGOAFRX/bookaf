package dev.pedrogomez.bookaf.application.port.in;

import dev.pedrogomez.bookaf.domain.order.CancelReason;
import dev.pedrogomez.bookaf.domain.order.Order;
import dev.pedrogomez.bookaf.domain.order.OrderStatus;
import dev.pedrogomez.bookaf.domain.order.OrderType;
import dev.pedrogomez.bookaf.domain.order.Side;
import dev.pedrogomez.bookaf.domain.order.TimeInForce;
import dev.pedrogomez.bookaf.domain.shared.AccountId;
import dev.pedrogomez.bookaf.domain.shared.OrderId;
import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Quantity;
import dev.pedrogomez.bookaf.domain.shared.Ticker;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/** Vista inmutable de una orden. */
public record OrderView(OrderId id, AccountId accountId, Ticker ticker, Side side, OrderType type, TimeInForce tif,
                        Optional<Price> limitPrice, Quantity original, Quantity filled, Quantity remaining,
                        OrderStatus status, Optional<CancelReason> cancelReason, long sequence, Instant acceptedAt) {

    public OrderView {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(limitPrice, "limitPrice");
        Objects.requireNonNull(cancelReason, "cancelReason");
    }

    public static OrderView from(Order order) {
        return new OrderView(order.id(), order.accountId(), order.ticker(), order.side(), order.type(), order.tif(),
                order.limitPrice(), order.original(), order.filled(), order.remaining(), order.status(),
                order.cancelReason(), order.sequence(), order.acceptedAt());
    }
}
