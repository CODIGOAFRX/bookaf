package dev.pedrogomez.bookaf.domain.breaker;

import dev.pedrogomez.bookaf.domain.shared.Price;

import java.util.Objects;
import java.util.Optional;

/** Banda de precios admisible. Sin referencia es abierta (ambos extremos vacíos). Extremos inclusivos. */
public record PriceBand(Optional<Price> lower, Optional<Price> upper) {

    private static final PriceBand OPEN = new PriceBand(Optional.empty(), Optional.empty());

    public PriceBand {
        Objects.requireNonNull(lower, "lower");
        Objects.requireNonNull(upper, "upper");
    }

    public static PriceBand open() {
        return OPEN;
    }

    public static PriceBand of(Price lower, Price upper) {
        return new PriceBand(Optional.of(lower), Optional.of(upper));
    }

    public boolean isOpen() {
        return lower.isEmpty() && upper.isEmpty();
    }

    public boolean contains(Price price) {
        boolean aboveLower = lower.map(l -> price.compareTo(l) >= 0).orElse(true);
        boolean belowUpper = upper.map(u -> price.compareTo(u) <= 0).orElse(true);
        return aboveLower && belowUpper;
    }
}
