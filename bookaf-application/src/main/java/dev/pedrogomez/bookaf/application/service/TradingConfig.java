package dev.pedrogomez.bookaf.application.service;

import dev.pedrogomez.bookaf.domain.ledger.TradeSettlement;
import dev.pedrogomez.bookaf.domain.risk.PreTradeRiskPolicy;
import dev.pedrogomez.bookaf.domain.shared.AccountId;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Parámetros de negociación.
 *
 * @param bookDepth profundidad del snapshot que viaja en {@code book.changed}
 */
public record TradingConfig(BigDecimal feeRate, BigDecimal marketCollar, AccountId houseAccount, int bookDepth) {

    public static final TradingConfig DEFAULT = new TradingConfig(TradeSettlement.DEFAULT_FEE_RATE,
            PreTradeRiskPolicy.DEFAULT_MARKET_COLLAR, DemoSeed.HOUSE, 10);

    public TradingConfig {
        Objects.requireNonNull(feeRate, "feeRate");
        Objects.requireNonNull(marketCollar, "marketCollar");
        Objects.requireNonNull(houseAccount, "houseAccount");
        if (feeRate.signum() < 0 || marketCollar.signum() < 0) {
            throw new IllegalArgumentException("La comisión y el collar no pueden ser negativos");
        }
        if (bookDepth < 1) {
            throw new IllegalArgumentException("bookDepth < 1");
        }
    }
}
