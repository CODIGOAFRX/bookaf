package dev.pedrogomez.bookaf.domain.breaker;

import dev.pedrogomez.bookaf.domain.shared.Price;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Cambio de estado del breaker pendiente de notificar.
 * En un HALTED llevan valor {@code haltedUntil}, {@code referencePrice} y (si se conoce) {@code triggerPrice}.
 */
public record BreakerTransition(MarketStatus status, Instant at, Optional<Instant> haltedUntil,
                                Optional<Price> referencePrice, Optional<Price> triggerPrice) {

    public BreakerTransition {
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(at, "at");
        Objects.requireNonNull(haltedUntil, "haltedUntil");
        Objects.requireNonNull(referencePrice, "referencePrice");
        Objects.requireNonNull(triggerPrice, "triggerPrice");
    }

    public boolean isHalt() {
        return status == MarketStatus.HALTED;
    }
}
