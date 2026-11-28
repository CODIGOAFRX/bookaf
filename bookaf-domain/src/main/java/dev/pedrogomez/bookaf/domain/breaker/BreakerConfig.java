package dev.pedrogomez.bookaf.domain.breaker;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Objects;

/** Parámetros del breaker de volatilidad (LULD simplificado). */
public record BreakerConfig(BigDecimal threshold, Duration window, Duration cooldown) {

    public static final BreakerConfig DEFAULT =
            new BreakerConfig(new BigDecimal("0.10"), Duration.ofSeconds(30), Duration.ofSeconds(15));

    public BreakerConfig {
        Objects.requireNonNull(threshold, "threshold");
        Objects.requireNonNull(window, "window");
        Objects.requireNonNull(cooldown, "cooldown");
        if (threshold.signum() <= 0 || threshold.compareTo(BigDecimal.ONE) >= 0) {
            throw new IllegalArgumentException("El umbral debe estar en (0, 1): " + threshold);
        }
        if (window.isNegative() || window.isZero() || cooldown.isNegative() || cooldown.isZero()) {
            throw new IllegalArgumentException("La ventana y el enfriamiento deben ser positivos");
        }
    }
}
