package dev.pedrogomez.bookaf.domain.book;

import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Quantity;

import java.util.Objects;

/** Nivel agregado del libro: precio, cantidad total pendiente y número de órdenes. */
public record Level(Price price, Quantity total, int orders) {

    public Level {
        Objects.requireNonNull(price, "price");
        Objects.requireNonNull(total, "total");
        if (orders < 0) {
            throw new IllegalArgumentException("orders < 0");
        }
    }
}
