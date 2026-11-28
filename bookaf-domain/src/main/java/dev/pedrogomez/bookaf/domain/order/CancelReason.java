package dev.pedrogomez.bookaf.domain.order;

public enum CancelReason {
    USER,
    IOC_REMAINDER,
    FOK_INSUFFICIENT_LIQUIDITY,
    MARKET_NO_LIQUIDITY,
    /** El resto de una MARKET no casa más allá de su precio de protección. */
    MARKET_PROTECTION,
    PRICE_BAND,
    DEMO_RESET,
    /** Orden en reposo cancelada porque la agresora era de la misma cuenta (prevención de auto-cruce). */
    SELF_TRADE_PREVENTION
}
