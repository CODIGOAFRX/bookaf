package dev.pedrogomez.bookaf.application.port.out;

import java.util.function.Supplier;

public interface TransactionRunner {

    /**
     * Ejecuta {@code work} de forma atómica: si lanza, nada de lo escrito dentro es visible después y la
     * excepción se propaga sin envolver. Dentro de la transacción se leen las propias escrituras.
     */
    <T> T inTransaction(Supplier<T> work);
}
