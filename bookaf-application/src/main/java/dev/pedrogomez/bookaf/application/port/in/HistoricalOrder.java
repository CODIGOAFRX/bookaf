package dev.pedrogomez.bookaf.application.port.in;

import dev.pedrogomez.bookaf.domain.order.OrderType;
import dev.pedrogomez.bookaf.domain.order.Side;
import dev.pedrogomez.bookaf.domain.order.TimeInForce;
import dev.pedrogomez.bookaf.domain.shared.AccountId;
import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Quantity;
import dev.pedrogomez.bookaf.domain.shared.Ticker;

import java.util.Objects;
import java.util.Optional;

/** Orden de un fichero de replay; {@code offsetMillis} fija el orden relativo de envío. */
public record HistoricalOrder(long offsetMillis, AccountId accountId, Ticker ticker, Side side, OrderType type,
                              TimeInForce tif, Quantity quantity, Optional<Price> limitPrice) {

    public HistoricalOrder {
        if (offsetMillis < 0) {
            throw new IllegalArgumentException("offsetMillis < 0");
        }
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(ticker, "ticker");
        Objects.requireNonNull(side, "side");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(tif, "tif");
        Objects.requireNonNull(quantity, "quantity");
        Objects.requireNonNull(limitPrice, "limitPrice");
    }

    public SubmitOrderCommand toCommand() {
        return new SubmitOrderCommand(Optional.empty(), accountId, ticker, side, type, tif, quantity, limitPrice);
    }
}
