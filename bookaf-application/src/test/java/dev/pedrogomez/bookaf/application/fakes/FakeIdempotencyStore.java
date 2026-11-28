package dev.pedrogomez.bookaf.application.fakes;

import dev.pedrogomez.bookaf.application.port.in.SubmitOrderResult;
import dev.pedrogomez.bookaf.application.port.out.IdempotencyStore;
import dev.pedrogomez.bookaf.application.port.out.StoredResult;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

public final class FakeIdempotencyStore implements IdempotencyStore, TxParticipant {

    private Map<String, StoredResult> results = new HashMap<>();

    @Override
    public Optional<StoredResult> find(String key) {
        return Optional.ofNullable(results.get(key));
    }

    @Override
    public void save(String key, String fingerprint, SubmitOrderResult result) {
        results.put(key, new StoredResult(fingerprint, result));
    }

    @Override
    public void reset() {
        results = new HashMap<>();
    }

    @Override
    public Object snapshot() {
        return new HashMap<>(results);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void restore(Object snapshot) {
        results = (Map<String, StoredResult>) snapshot;
    }
}
