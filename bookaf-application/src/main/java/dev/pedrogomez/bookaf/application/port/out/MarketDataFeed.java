package dev.pedrogomez.bookaf.application.port.out;

/** Liquidez simulada de los market makers. */
public interface MarketDataFeed {

    void setLiquidityEnabled(boolean enabled);

    boolean liquidityEnabled();

    /** Coloca el libro inicial determinista (tras un reset de demo). */
    void reseed();
}
