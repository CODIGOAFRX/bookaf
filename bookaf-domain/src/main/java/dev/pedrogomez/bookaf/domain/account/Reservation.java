package dev.pedrogomez.bookaf.domain.account;

import dev.pedrogomez.bookaf.domain.shared.Money;
import dev.pedrogomez.bookaf.domain.shared.OrderId;
import dev.pedrogomez.bookaf.domain.shared.Ticker;

import java.util.Objects;

/**
 * Bloqueo de recursos de una orden viva. Una BUY reserva {@code cash} (nocional + comisión máxima);
 * una SELL reserva {@code shares}. Ambas reservan {@code exposure} = nocional pendiente.
 */
public record Reservation(OrderId orderId, Money cash, Ticker ticker, long shares, Money exposure) {

    public Reservation {
        Objects.requireNonNull(orderId, "orderId");
        Objects.requireNonNull(cash, "cash");
        Objects.requireNonNull(ticker, "ticker");
        Objects.requireNonNull(exposure, "exposure");
        if (cash.isNegative() || exposure.isNegative() || shares < 0) {
            throw new IllegalArgumentException("Una reserva no puede tener importes negativos");
        }
    }

    public boolean isEmpty() {
        return cash.isZero() && shares == 0 && exposure.isZero();
    }
}
