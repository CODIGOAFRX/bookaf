package dev.pedrogomez.bookaf.application.port.in;

import dev.pedrogomez.bookaf.domain.shared.DomainException;

public class IdempotencyConflictException extends DomainException {

    public static final String CODE = "IDEMPOTENCY_CONFLICT";

    private final String key;

    public IdempotencyConflictException(String key) {
        super(CODE, "La Idempotency-Key «" + key + "» ya se usó con otra orden");
        this.key = key;
    }

    public String key() {
        return key;
    }
}
