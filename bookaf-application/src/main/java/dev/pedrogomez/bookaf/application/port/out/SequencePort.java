package dev.pedrogomez.bookaf.application.port.out;

/** Secuencias con nombre ({@link #ORDER}, {@link #TRADE}): estrictamente crecientes, desde 1. */
public interface SequencePort {

    String ORDER = "order";
    String TRADE = "trade";

    long next(String sequenceName);
}
