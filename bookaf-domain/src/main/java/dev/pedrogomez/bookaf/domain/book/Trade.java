package dev.pedrogomez.bookaf.domain.book;

import dev.pedrogomez.bookaf.domain.order.Side;
import dev.pedrogomez.bookaf.domain.shared.AccountId;
import dev.pedrogomez.bookaf.domain.shared.Money;
import dev.pedrogomez.bookaf.domain.shared.OrderId;
import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Quantity;
import dev.pedrogomez.bookaf.domain.shared.Ticker;
import dev.pedrogomez.bookaf.domain.shared.TradeId;

import java.time.Instant;
import java.util.Objects;

/** Ejecución entre una orden agresora y una orden en reposo (maker), al precio del maker. */
public record Trade(TradeId id, Ticker ticker, Price price, Quantity quantity, OrderId buyOrderId,
                    OrderId sellOrderId, AccountId buyAccount, AccountId sellAccount, Side aggressor,
                    Instant executedAt, long sequence) {

    public Trade {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(ticker, "ticker");
        Objects.requireNonNull(price, "price");
        Objects.requireNonNull(quantity, "quantity");
        Objects.requireNonNull(buyOrderId, "buyOrderId");
        Objects.requireNonNull(sellOrderId, "sellOrderId");
        Objects.requireNonNull(buyAccount, "buyAccount");
        Objects.requireNonNull(sellAccount, "sellAccount");
        Objects.requireNonNull(aggressor, "aggressor");
        Objects.requireNonNull(executedAt, "executedAt");
        if (!quantity.isPositive()) {
            throw new IllegalArgumentException("Un trade necesita cantidad positiva");
        }
    }

    public Money notional() {
        return price.times(quantity);
    }
}
