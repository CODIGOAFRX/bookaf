package dev.pedrogomez.bookaf.adapter.out.memory;

import dev.pedrogomez.bookaf.application.port.in.SubmitOrderResult;
import dev.pedrogomez.bookaf.application.port.out.IdempotencyStore;
import dev.pedrogomez.bookaf.application.port.out.StoredResult;

import java.util.Objects;
import java.util.Optional;
import java.util.function.UnaryOperator;

/** Resultados idempotentes en memoria. Los resultados son inmutables, así que no se copian. */
public final class InMemoryIdempotencyStore implements IdempotencyStore {

    private final TransactionalMap<String, StoredResult> results;

    public InMemoryIdempotencyStore(InMemoryTransactionRunner tx) {
        this.results = new TransactionalMap<>(tx, UnaryOperator.identity());
    }

    @Override
    public Optional<StoredResult> find(String key) {
        return results.get(Objects.requireNonNull(key, "key"));
    }

    @Override
    public void save(String key, String fingerprint, SubmitOrderResult result) {
        results.put(Objects.requireNonNull(key, "key"), new StoredResult(fingerprint, result));
    }

    @Override
    public void reset() {
        results.clear();
    }
}
