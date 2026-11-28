package dev.pedrogomez.bookaf.domain.account;

import dev.pedrogomez.bookaf.domain.shared.Money;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.Optional;

/**
 * Límites de riesgo de una cuenta.
 *
 * @param fatFingerThreshold desviación máxima del precio límite frente a la referencia (p. ej. 0.05); vacío = sin control
 */
public record RiskProfile(Money maxExposure, Optional<BigDecimal> fatFingerThreshold, boolean marketMaker) {

    public RiskProfile {
        Objects.requireNonNull(maxExposure, "maxExposure");
        Objects.requireNonNull(fatFingerThreshold, "fatFingerThreshold");
        if (maxExposure.isNegative()) {
            throw new IllegalArgumentException("La exposición máxima no puede ser negativa");
        }
        fatFingerThreshold.ifPresent(t -> {
            if (t.signum() <= 0) {
                throw new IllegalArgumentException("El umbral fat-finger debe ser positivo");
            }
        });
    }

    /** Perfil sin capacidad de operar (cuentas técnicas como HOUSE o SYSTEM). */
    public static RiskProfile none() {
        return new RiskProfile(Money.ZERO, Optional.empty(), false);
    }
}
