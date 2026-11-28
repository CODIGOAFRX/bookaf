package dev.pedrogomez.bookaf.domain.ledger;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Resultado de verificar el ledger.
 *
 * @param balanced            todos los asientos cuadran y Σ DEBIT = Σ CREDIT por activo en el total
 * @param chainIntact         secuencias contiguas desde 1, cada {@code previousHash} enlaza y cada hash se recalcula igual
 * @param firstBrokenSequence primera secuencia donde falla la cadena
 */
public record IntegrityReport(boolean balanced, boolean chainIntact, Map<String, BigDecimal> totalDebits,
                              Map<String, BigDecimal> totalCredits, long entries, Optional<Long> firstBrokenSequence) {

    public IntegrityReport {
        totalDebits = Collections.unmodifiableMap(new TreeMap<>(totalDebits));
        totalCredits = Collections.unmodifiableMap(new TreeMap<>(totalCredits));
        Objects.requireNonNull(firstBrokenSequence, "firstBrokenSequence");
    }

    public boolean ok() {
        return balanced && chainIntact;
    }
}
