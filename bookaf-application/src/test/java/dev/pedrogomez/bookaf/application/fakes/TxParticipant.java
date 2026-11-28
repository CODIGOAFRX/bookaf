package dev.pedrogomez.bookaf.application.fakes;

/** Doble transaccional: el {@link FakeTransactionRunner} toma una foto al empezar y la restaura si algo lanza. */
public interface TxParticipant {

    Object snapshot();

    void restore(Object snapshot);

    default void afterCommit() {
    }
}
