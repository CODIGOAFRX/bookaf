package dev.pedrogomez.bookaf.domain.order;

import dev.pedrogomez.bookaf.domain.shared.DomainException;
import dev.pedrogomez.bookaf.domain.shared.OrderId;

public class OrderNotFoundException extends DomainException {

    public static final String CODE = "ORDER_NOT_FOUND";

    private final OrderId orderId;

    public OrderNotFoundException(OrderId orderId) {
        super(CODE, "La orden " + orderId + " no está en el libro");
        this.orderId = orderId;
    }

    public OrderId orderId() {
        return orderId;
    }
}
