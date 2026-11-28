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

/** Petición de alta de orden. La coherencia tipo/precio/TIF la valida el dominio al crear la orden. */
public record SubmitOrderCommand(Optional<String> idempotencyKey, AccountId accountId, Ticker ticker, Side side,
                                 OrderType type, TimeInForce tif, Quantity quantity, Optional<Price> limitPrice) {

    public static final int MAX_IDEMPOTENCY_KEY_LENGTH = 128;

    public SubmitOrderCommand {
        Objects.requireNonNull(idempotencyKey, "idempotencyKey");
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(ticker, "ticker");
        Objects.requireNonNull(side, "side");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(tif, "tif");
        Objects.requireNonNull(quantity, "quantity");
        Objects.requireNonNull(limitPrice, "limitPrice");
        idempotencyKey.ifPresent(key -> {
            if (key.isBlank() || key.length() > MAX_IDEMPOTENCY_KEY_LENGTH) {
                throw new IllegalArgumentException("La Idempotency-Key debe tener entre 1 y "
                        + MAX_IDEMPOTENCY_KEY_LENGTH + " caracteres");
            }
        });
        if (!quantity.isPositive()) {
            throw new IllegalArgumentException("La cantidad debe ser mayor que cero");
        }
    }

    public static SubmitOrderCommand limit(AccountId account, Ticker ticker, Side side, Quantity quantity, Price price,
                                           TimeInForce tif) {
        return new SubmitOrderCommand(Optional.empty(), account, ticker, side, OrderType.LIMIT, tif, quantity,
                Optional.of(price));
    }

    public static SubmitOrderCommand market(AccountId account, Ticker ticker, Side side, Quantity quantity) {
        return new SubmitOrderCommand(Optional.empty(), account, ticker, side, OrderType.MARKET, TimeInForce.IOC,
                quantity, Optional.empty());
    }

    public SubmitOrderCommand withIdempotencyKey(String key) {
        return new SubmitOrderCommand(Optional.of(key), accountId, ticker, side, type, tif, quantity, limitPrice);
    }
}
