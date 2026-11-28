package dev.pedrogomez.bookaf.domain.ledger;

import dev.pedrogomez.bookaf.domain.book.Trade;
import dev.pedrogomez.bookaf.domain.shared.AccountId;
import dev.pedrogomez.bookaf.domain.shared.Money;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Liquidación de un trade en partida doble. Cada parte paga {@code fee = floor(p·q·feeRate, 2)} a la casa.
 * El FLOOR por trade (a favor del cliente) garantiza que la suma de comisiones de una orden troceada en varios
 * trades nunca supera la comisión máxima reservada, que se redondea con CEILING sobre el total.
 * <ul>
 *   <li>CREDIT comprador CASH {@code p·q + fee}</li>
 *   <li>DEBIT vendedor CASH {@code p·q − fee}</li>
 *   <li>DEBIT casa FEES {@code 2·fee} (se omite si la comisión es cero)</li>
 *   <li>DEBIT comprador SECURITIES {@code q} · CREDIT vendedor SECURITIES {@code q}</li>
 * </ul>
 */
public final class TradeSettlement {

    public static final BigDecimal DEFAULT_FEE_RATE = new BigDecimal("0.0005");

    private TradeSettlement() {
    }

    /** Comisión por parte: {@code p·q·feeRate} redondeado hacia abajo (FLOOR) al céntimo. */
    public static Money feeFor(Money notional, BigDecimal feeRate) {
        Objects.requireNonNull(feeRate, "feeRate");
        if (feeRate.signum() < 0) {
            throw new IllegalArgumentException("La tasa de comisión no puede ser negativa");
        }
        return Money.of(notional.amount().multiply(feeRate).setScale(Money.SCALE, RoundingMode.FLOOR));
    }

    public static EntryDraft entryFor(Trade trade, BigDecimal feeRate, AccountId house) {
        Objects.requireNonNull(trade, "trade");
        Objects.requireNonNull(house, "house");
        Money notional = trade.notional();
        Money fee = feeFor(notional, feeRate);
        BigDecimal shares = BigDecimal.valueOf(trade.quantity().units());

        List<Posting> postings = new ArrayList<>(5);
        postings.add(Posting.credit(LedgerAccount.cash(trade.buyAccount()), notional.plus(fee).amount()));
        postings.add(Posting.debit(LedgerAccount.cash(trade.sellAccount()), notional.minus(fee).amount()));
        if (fee.isPositive()) {
            postings.add(Posting.debit(LedgerAccount.fees(house), fee.plus(fee).amount()));
        }
        postings.add(Posting.debit(LedgerAccount.securities(trade.buyAccount(), trade.ticker()), shares));
        postings.add(Posting.credit(LedgerAccount.securities(trade.sellAccount(), trade.ticker()), shares));

        String description = trade.ticker() + " " + trade.quantity() + " @ " + trade.price()
                + " · " + trade.buyAccount() + " compra a " + trade.sellAccount();
        return new EntryDraft(EntryKind.TRADE, description, Optional.of(trade.id()), postings);
    }
}
