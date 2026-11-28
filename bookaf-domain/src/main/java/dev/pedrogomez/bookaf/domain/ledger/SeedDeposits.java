package dev.pedrogomez.bookaf.domain.ledger;

import dev.pedrogomez.bookaf.domain.shared.AccountId;
import dev.pedrogomez.bookaf.domain.shared.Money;
import dev.pedrogomez.bookaf.domain.shared.Ticker;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Asientos de depósito inicial. Efectivo: DEBIT cuenta CASH / CREDIT {@code SYSTEM:EQUITY:EUR}.
 * Títulos: DEBIT cuenta SECURITIES[T] / CREDIT {@code SYSTEM:EQUITY:T}.
 */
public final class SeedDeposits {

    private SeedDeposits() {
    }

    /** Un único asiento con el efectivo y todos los títulos de una cuenta; vacío si no hay nada que depositar. */
    public static Optional<EntryDraft> depositFor(AccountId owner, Money cash, Map<Ticker, Long> shares, AccountId system) {
        Objects.requireNonNull(owner, "owner");
        Objects.requireNonNull(cash, "cash");
        Objects.requireNonNull(system, "system");
        if (cash.isNegative()) {
            throw new IllegalArgumentException("Un depósito no puede ser negativo");
        }
        List<Posting> postings = new ArrayList<>();
        if (cash.isPositive()) {
            postings.add(Posting.debit(LedgerAccount.cash(owner), cash.amount()));
            postings.add(Posting.credit(LedgerAccount.equity(system, Money.CURRENCY), cash.amount()));
        }
        shares.forEach((ticker, units) -> {
            if (units < 0) {
                throw new IllegalArgumentException("Un depósito de títulos no puede ser negativo");
            }
            if (units > 0) {
                BigDecimal amount = BigDecimal.valueOf(units);
                postings.add(Posting.debit(LedgerAccount.securities(owner, ticker), amount));
                postings.add(Posting.credit(LedgerAccount.equity(system, ticker.symbol()), amount));
            }
        });
        if (postings.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new EntryDraft(EntryKind.DEPOSIT, "Depósito inicial de " + owner, Optional.empty(), postings));
    }
}
