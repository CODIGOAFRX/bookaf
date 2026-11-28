package dev.pedrogomez.bookaf.domain.shared;

import java.util.Objects;

public record OrderId(String value) {

    public OrderId {
        Objects.requireNonNull(value, "value");
        if (value.isBlank()) {
            throw new IllegalArgumentException("El id de orden no puede estar vacío");
        }
    }

    public static OrderId of(String value) {
        return new OrderId(value);
    }

    public static OrderId next(long seq) {
        return new OrderId("O-" + seq);
    }

    @Override
    public String toString() {
        return value;
    }
}
