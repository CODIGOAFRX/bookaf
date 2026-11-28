package dev.pedrogomez.bookaf.adapter.out.memory;

/**
 * Recurso que participa en las transacciones de {@link InMemoryTransactionRunner}. Cada transacción le pide un
 * espacio de trabajo propio ({@link #begin()}) donde se preparan las escrituras; solo se aplican en {@link #commit}.
 *
 * @param <W> tipo del espacio de trabajo (staging) del recurso
 */
interface TxResource<W> {

    /** Espacio de trabajo vacío para una transacción nueva. */
    W begin();

    /** Comprueba, bajo el cerrojo de commit, que el staging aún se puede aplicar. Lanza si hay conflicto. */
    default void validate(W workspace) {
    }

    /** Aplica el staging al estado confirmado (bajo el cerrojo de commit). */
    void commit(W workspace);

    /** Se ejecuta tras confirmar todos los recursos y fuera del cerrojo (p. ej. entregar eventos). */
    default void afterCommit(W workspace) {
    }
}
