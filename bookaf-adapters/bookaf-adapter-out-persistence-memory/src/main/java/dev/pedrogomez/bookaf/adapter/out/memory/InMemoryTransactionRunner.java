package dev.pedrogomez.bookaf.adapter.out.memory;

import dev.pedrogomez.bookaf.application.port.out.TransactionRunner;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Transacciones todo-o-nada en memoria por <b>staging</b>: cada hilo con una transacción abierta escribe en espacios de
 * trabajo propios de cada recurso; las lecturas de esa transacción ven sus escrituras superpuestas al estado
 * confirmado; el resto de hilos solo ve lo confirmado. Al terminar sin excepción, todos los recursos validan y aplican
 * su staging bajo un cerrojo de escritura global (las lecturas fuera de transacción toman el de lectura, así que nunca
 * ven un commit a medias); después se ejecutan los {@code afterCommit} (entrega de eventos). Si el trabajo lanza, el
 * staging se descarta y la excepción sale sin envolver.
 *
 * <p>Las transacciones anidadas se unen a la externa (sin savepoints). No hay control optimista de versiones salvo en
 * el diario (encadenado por hash): la serialización de escritores la garantiza el sequencer de la aplicación.
 */
public final class InMemoryTransactionRunner implements TransactionRunner {

    private final ThreadLocal<Tx> current = new ThreadLocal<>();
    private final ReentrantReadWriteLock storeLock = new ReentrantReadWriteLock(true);

    /** Transacción en curso de un hilo: espacios de trabajo por recurso, en orden de primer uso. */
    private static final class Tx {
        private final Map<TxResource<?>, Object> workspaces = new LinkedHashMap<>();
    }

    @Override
    public <T> T inTransaction(Supplier<T> work) {
        Objects.requireNonNull(work, "work");
        if (current.get() != null) {
            return work.get();
        }
        Tx tx = new Tx();
        current.set(tx);
        T result;
        try {
            result = work.get();
        } finally {
            current.remove();
        }
        commit(tx);
        return result;
    }

    /** {@code true} si el hilo actual tiene una transacción abierta. */
    public boolean inTransaction() {
        return current.get() != null;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void commit(Tx tx) {
        storeLock.writeLock().lock();
        try {
            tx.workspaces.forEach((resource, ws) -> ((TxResource) resource).validate(ws));
            tx.workspaces.forEach((resource, ws) -> ((TxResource) resource).commit(ws));
        } finally {
            storeLock.writeLock().unlock();
        }
        tx.workspaces.forEach((resource, ws) -> ((TxResource) resource).afterCommit(ws));
    }

    /**
     * Escritura: dentro de una transacción opera sobre el staging del recurso; fuera, abre una transacción propia
     * (autocommit) para que la escritura sea igualmente atómica.
     */
    <W, T> T write(TxResource<W> resource, Function<W, T> operation) {
        if (current.get() == null) {
            return inTransaction(() -> operation.apply(workspace(resource)));
        }
        return operation.apply(workspace(resource));
    }

    /**
     * Lectura consistente: recibe el staging del recurso en la transacción actual o {@code null} si no hay
     * transacción (o el recurso aún no se ha tocado en ella). Se ejecuta con el cerrojo de lectura.
     */
    @SuppressWarnings("unchecked")
    <W, T> T read(TxResource<W> resource, Function<W, T> operation) {
        Tx tx = current.get();
        W ws = tx == null ? null : (W) tx.workspaces.get(resource);
        storeLock.readLock().lock();
        try {
            return operation.apply(ws);
        } finally {
            storeLock.readLock().unlock();
        }
    }

    /** Staging del recurso en la transacción actual, creándolo si hace falta; {@code null} sin transacción. */
    @SuppressWarnings("unchecked")
    <W> W workspace(TxResource<W> resource) {
        Tx tx = current.get();
        if (tx == null) {
            return null;
        }
        return (W) tx.workspaces.computeIfAbsent(resource, r -> r.begin());
    }
}
