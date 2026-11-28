package dev.pedrogomez.bookaf.domain.ledger;

import dev.pedrogomez.bookaf.domain.shared.AccountId;
import dev.pedrogomez.bookaf.domain.shared.Money;
import dev.pedrogomez.bookaf.domain.shared.Ticker;

import java.util.Objects;

/** Cuenta contable: titular, naturaleza y activo ({@code "EUR"} o el símbolo del ticker). */
public record LedgerAccount(AccountId owner, LedgerAccountKind kind, String asset) {

    public LedgerAccount {
        Objects.requireNonNull(owner, "owner");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(asset, "asset");
        if (asset.isBlank()) {
            throw new IllegalArgumentException("El activo no puede estar vacío");
        }
        boolean money = Money.CURRENCY.equals(asset);
        if ((kind == LedgerAccountKind.CASH || kind == LedgerAccountKind.FEES) && !money) {
            throw new IllegalArgumentException("Las cuentas " + kind + " son en " + Money.CURRENCY);
        }
        if (kind == LedgerAccountKind.SECURITIES) {
            Ticker.of(asset);
        }
    }

    public static LedgerAccount cash(AccountId owner) {
        return new LedgerAccount(owner, LedgerAccountKind.CASH, Money.CURRENCY);
    }

    public static LedgerAccount securities(AccountId owner, Ticker ticker) {
        return new LedgerAccount(owner, LedgerAccountKind.SECURITIES, ticker.symbol());
    }

    public static LedgerAccount fees(AccountId owner) {
        return new LedgerAccount(owner, LedgerAccountKind.FEES, Money.CURRENCY);
    }

    public static LedgerAccount equity(AccountId owner, String asset) {
        return new LedgerAccount(owner, LedgerAccountKind.EQUITY, asset);
    }

    /** Forma canónica {@code OWNER:KIND:ASSET}, p. ej. {@code SYSTEM:EQUITY:EUR}. */
    public String canonical() {
        return owner.value() + ":" + kind + ":" + asset;
    }

    @Override
    public String toString() {
        return canonical();
    }
}
