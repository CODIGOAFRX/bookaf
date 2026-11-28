package dev.pedrogomez.bookaf.application.port.in;

import dev.pedrogomez.bookaf.domain.shared.Ticker;

import java.math.BigDecimal;

public interface ManageChaosUseCase {

    /** @param percent caída como fracción en (0, 1): {@code 0.15} = −15 % */
    ChaosOutcome flashCrash(Ticker ticker, BigDecimal percent);

    ChaosOutcome burst(Ticker ticker, int count);

    void setMarketMakers(boolean enabled);

    boolean marketMakersEnabled();

    void resetDemo();
}
