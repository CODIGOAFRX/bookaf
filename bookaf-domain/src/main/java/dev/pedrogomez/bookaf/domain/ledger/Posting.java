package dev.pedrogomez.bookaf.domain.ledger;

import dev.pedrogomez.bookaf.domain.shared.Money;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Apunte de un asiento. {@code amount > 0}: en EUR con escala 2, en títulos entero (escala 0).
 * No redondea: un importe con más precisión de la admitida se rechaza.
 */
public record Posting(LedgerAccount account, Direction direction, BigDecimal amount, String asset) {

    public Posting {
        Objects.requireNonNull(account, "account");
        Objects.requireNonNull(direction, "direction");
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(asset, "asset");
        if (!account.asset().equals(asset)) {
            throw new IllegalArgumentException("El activo del apunte (" + asset + ") no coincide con el de la cuenta " + account);
        }
        if (amount.signum() <= 0) {
            throw new IllegalArgumentException("El importe de un apunte debe ser positivo: " + amount.toPlainString());
        }
        int scale = Money.CURRENCY.equals(asset) ? Money.SCALE : 0;
        try {
            amount = amount.setScale(scale, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException e) {
            throw new IllegalArgumentException("Importe con demasiados decimales para " + asset + ": " + amount.toPlainString(), e);
        }
    }

    public static Posting debit(LedgerAccount account, BigDecimal amount) {
        return new Posting(account, Direction.DEBIT, amount, account.asset());
    }

    public static Posting credit(LedgerAccount account, BigDecimal amount) {
        return new Posting(account, Direction.CREDIT, amount, account.asset());
    }

    /** {@code +amount} si es DEBIT, {@code −amount} si es CREDIT. */
    public BigDecimal signedAmount() {
        return direction == Direction.DEBIT ? amount : amount.negate();
    }

    /** Forma canónica usada en el hash: {@code OWNER:KIND:ASSET:DIRECTION:amount}. */
    public String canonical() {
        return account.canonical() + ":" + direction + ":" + amount.toPlainString();
    }
}
