package dev.pedrogomez.bookaf.adapter.out.memory;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.UnaryOperator;

/**
 * Mapa ordenado transaccional: estado confirmado + staging por transacción ({@code put} y {@code clear}).
 * Guarda y devuelve copias ({@code copier}) para que nadie modifique lo confirmado desde fuera.
 */
final class TransactionalMap<K extends Comparable<? super K>, V> implements TxResource<TransactionalMap.Workspace<K, V>> {

    /** Staging: si {@code cleared}, el estado confirmado no cuenta; {@code staged} se superpone. */
    static final class Workspace<K, V> {
        private boolean cleared;
        private final Map<K, V> staged = new TreeMap<>();
    }

    private final InMemoryTransactionRunner tx;
    private final UnaryOperator<V> copier;
    private final TreeMap<K, V> committed = new TreeMap<>();

    TransactionalMap(InMemoryTransactionRunner tx, UnaryOperator<V> copier) {
        this.tx = Objects.requireNonNull(tx, "tx");
        this.copier = Objects.requireNonNull(copier, "copier");
    }

    Optional<V> get(K key) {
        return tx.read(this, ws -> Optional.ofNullable(rawGet(ws, key)).map(copier));
    }

    boolean containsKey(K key) {
        return tx.read(this, ws -> rawGet(ws, key) != null);
    }

    void put(K key, V value) {
        V copy = copier.apply(value);
        tx.write(this, ws -> ws.staged.put(key, copy));
    }

    void clear() {
        tx.write(this, ws -> {
            ws.cleared = true;
            ws.staged.clear();
            return null;
        });
    }

    /** Copias de todos los valores, ordenados por clave. */
    List<V> values() {
        return tx.read(this, ws -> view(ws).values().stream().map(copier).toList());
    }

    List<K> keys() {
        return tx.read(this, ws -> List.copyOf(view(ws).keySet()));
    }

    private V rawGet(Workspace<K, V> ws, K key) {
        if (ws != null) {
            V staged = ws.staged.get(key);
            if (staged != null || ws.cleared) {
                return staged;
            }
        }
        return committed.get(key);
    }

    private Map<K, V> view(Workspace<K, V> ws) {
        if (ws == null) {
            return committed;
        }
        TreeMap<K, V> merged = ws.cleared ? new TreeMap<>() : new TreeMap<>(committed);
        merged.putAll(ws.staged);
        return merged;
    }

    @Override
    public Workspace<K, V> begin() {
        return new Workspace<>();
    }

    @Override
    public void commit(Workspace<K, V> ws) {
        if (ws.cleared) {
            committed.clear();
        }
        committed.putAll(ws.staged);
    }
}
