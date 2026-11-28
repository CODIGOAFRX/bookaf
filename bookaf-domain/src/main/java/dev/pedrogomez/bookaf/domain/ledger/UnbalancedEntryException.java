package dev.pedrogomez.bookaf.domain.ledger;

import dev.pedrogomez.bookaf.domain.shared.DomainException;

/** El asiento no cuadra (Σ DEBIT ≠ Σ CREDIT en algún activo) o tiene menos de dos apuntes. */
public class UnbalancedEntryException extends DomainException {

    public static final String CODE = "UNBALANCED_ENTRY";

    public UnbalancedEntryException(String message) {
        super(CODE, message);
    }
}
