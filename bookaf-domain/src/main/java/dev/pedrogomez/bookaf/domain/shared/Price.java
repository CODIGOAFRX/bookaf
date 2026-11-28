package dev.pedrogomez.bookaf.domain.shared;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/** Precio positivo con tick de 0,01 (escala 2). No redondea: un precio con más decimales se rechaza. */
public record Price(BigDecimal value) implements Comparable<Price> {

    public static final int SCALE = 2;
    public static final BigDecimal TICK = new BigDecimal("0.01");
    private static final int DEVIATION_SCALE = 6;

    public Price {
        Objects.requireNonNull(value, "value");
        if (value.signum() <= 0) {
            throw new IllegalArgumentException("El precio debe ser mayor que cero: " + value.toPlainString());
        }
        if (value.stripTrailingZeros().scale() > SCALE) {
            throw new IllegalArgumentException("El precio no respeta el tick de 0,01: " + value.toPlainString());
        }
        value = value.setScale(SCALE, RoundingMode.UNNECESSARY);
    }

    public static Price of(String value) {
        Objects.requireNonNull(value, "value");
        try {
            return new Price(new BigDecimal(value.trim()));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Precio no válido: " + value, e);
        }
    }

    public static Price of(BigDecimal value) {
        return new Price(value);
    }

    /** Ajusta un valor arbitrario al tick con el redondeo indicado; nunca baja de un tick. */
    public static Price ofRounded(BigDecimal value, RoundingMode rounding) {
        Objects.requireNonNull(value, "value");
        Objects.requireNonNull(rounding, "rounding");
        return new Price(value.setScale(SCALE, rounding).max(TICK));
    }

    /** Punto medio entre dos precios, redondeado al tick con HALF_EVEN. */
    public static Price midpoint(Price a, Price b) {
        BigDecimal mid = a.value.add(b.value).divide(BigDecimal.TWO, SCALE + 2, RoundingMode.HALF_EVEN);
        return ofRounded(mid, RoundingMode.HALF_EVEN);
    }

    public Money times(Quantity quantity) {
        return new Money(value.multiply(BigDecimal.valueOf(quantity.units())));
    }

    /** Desviación absoluta relativa a {@code ref}: |this − ref| / ref, escala 6 y HALF_EVEN. */
    public BigDecimal deviationFrom(Price ref) {
        return value.subtract(ref.value).abs().divide(ref.value, DEVIATION_SCALE, RoundingMode.HALF_EVEN);
    }

    public boolean isAbove(Price other) {
        return compareTo(other) > 0;
    }

    public boolean isBelow(Price other) {
        return compareTo(other) < 0;
    }

    @Override
    public int compareTo(Price other) {
        return value.compareTo(other.value);
    }

    @Override
    public String toString() {
        return value.toPlainString();
    }
}
