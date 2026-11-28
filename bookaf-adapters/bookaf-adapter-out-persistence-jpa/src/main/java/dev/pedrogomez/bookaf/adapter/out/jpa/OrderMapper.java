package dev.pedrogomez.bookaf.adapter.out.jpa;

import dev.pedrogomez.bookaf.adapter.out.jpa.entity.OrderEntity;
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

import java.util.Optional;

/** Traducción entre {@link Order} (dominio) y {@link OrderEntity} (JPA). */
final class OrderMapper {

    private OrderMapper() {
    }

    static OrderEntity toNewEntity(Order order) {
        OrderEntity entity = new OrderEntity(order.id().value(), order.accountId().value(), order.ticker().symbol(),
                order.side().name(), order.type().name(), order.tif().name(),
                order.limitPrice().map(Price::value).orElse(null), order.original().units(), order.sequence(),
                order.acceptedAt());
        updateState(entity, order);
        return entity;
    }

    static void updateState(OrderEntity entity, Order order) {
        entity.updateState(order.filled().units(), order.status().name(),
                order.cancelReason().map(Enum::name).orElse(null));
    }

    static Order toDomain(OrderEntity e) {
        return Order.rehydrate(OrderId.of(e.getId()), AccountId.of(e.getAccountId()), Ticker.of(e.getTicker()),
                Side.valueOf(e.getSide()), OrderType.valueOf(e.getOrderType()), TimeInForce.valueOf(e.getTif()),
                Optional.ofNullable(e.getLimitPrice()).map(Price::of), Quantity.of(e.getOriginalQty()),
                new Quantity(e.getFilledQty()), OrderStatus.valueOf(e.getStatus()),
                Optional.ofNullable(e.getCancelReason()).map(CancelReason::valueOf), e.getSequence(),
                e.getAcceptedAt());
    }
}
