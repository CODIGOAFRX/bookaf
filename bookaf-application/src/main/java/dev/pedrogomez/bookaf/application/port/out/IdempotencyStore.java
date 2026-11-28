package dev.pedrogomez.bookaf.application.port.out;

import dev.pedrogomez.bookaf.application.port.in.SubmitOrderResult;

import java.util.Optional;

public interface IdempotencyStore {

    Optional<StoredResult> find(String key);

    void save(String key, String fingerprint, SubmitOrderResult result);

    void reset();
}
