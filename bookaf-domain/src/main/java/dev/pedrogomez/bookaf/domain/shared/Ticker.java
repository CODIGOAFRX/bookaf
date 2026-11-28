package dev.pedrogomez.bookaf.domain.shared;

import java.util.Objects;
import java.util.regex.Pattern;

/** Símbolo bursátil: de 1 a 6 letras mayúsculas. */
public record Ticker(String symbol) implements Comparable<Ticker> {

    private static final Pattern FORMAT = Pattern.compile("^[A-Z]{1,6}$");

    public Ticker {
        Objects.requireNonNull(symbol, "symbol");
        if (!FORMAT.matcher(symbol).matches()) {
            throw new IllegalArgumentException("Ticker no válido: " + symbol);
        }
    }

    public static Ticker of(String symbol) {
        return new Ticker(symbol);
    }

    @Override
    public int compareTo(Ticker other) {
        return symbol.compareTo(other.symbol);
    }

    @Override
    public String toString() {
        return symbol;
    }
}
