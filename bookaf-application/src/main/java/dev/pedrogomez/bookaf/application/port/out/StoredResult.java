package dev.pedrogomez.bookaf.application.port.out;

import dev.pedrogomez.bookaf.application.port.in.SubmitOrderResult;

import java.util.Objects;

public record StoredResult(String fingerprint, SubmitOrderResult result) {

    public StoredResult {
        Objects.requireNonNull(fingerprint, "fingerprint");
        Objects.requireNonNull(result, "result");
    }
}
