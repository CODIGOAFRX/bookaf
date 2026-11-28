package dev.pedrogomez.bookaf.domain.shared;

/**
 * Cantidad entera de títulos. Las órdenes exigen {@code > 0} ({@link #of(long)});
 * el cero solo aparece como acumulador ({@link #zero()}) o como resultado de {@link #minus(Quantity)}.
 */
public record Quantity(long units) implements Comparable<Quantity> {

    private static final Quantity ZERO = new Quantity(0);

    public Quantity {
        if (units < 0) {
            throw new IllegalArgumentException("La cantidad no puede ser negativa: " + units);
        }
    }

    public static Quantity of(long units) {
        if (units <= 0) {
            throw new IllegalArgumentException("La cantidad debe ser mayor que cero: " + units);
        }
        return new Quantity(units);
    }

    public static Quantity zero() {
        return ZERO;
    }

    public Quantity plus(Quantity other) {
        return new Quantity(Math.addExact(units, other.units));
    }

    public Quantity minus(Quantity other) {
        if (other.units > units) {
            throw new IllegalArgumentException("La resta dejaría una cantidad negativa: " + units + " − " + other.units);
        }
        return new Quantity(units - other.units);
    }

    public Quantity min(Quantity other) {
        return units <= other.units ? this : other;
    }

    public boolean isZero() {
        return units == 0;
    }

    public boolean isPositive() {
        return units > 0;
    }

    @Override
    public int compareTo(Quantity other) {
        return Long.compare(units, other.units);
    }

    @Override
    public String toString() {
        return Long.toString(units);
    }
}
