package dev.pedrogomez.bookaf.domain.shared;

import java.util.Objects;

public record TradeId(String value) {

    public TradeId {
        Objects.requireNonNull(value, "value");
        if (value.isBlank()) {
            throw new IllegalArgumentException("El id de trade no puede estar vacío");
        }
    }

    public static TradeId of(String value) {
        return new TradeId(value);
    }

    public static TradeId next(long seq) {
        return new TradeId("T-" + seq);
    }

    @Override
    public String toString() {
        return value;
    }
}
