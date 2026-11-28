package dev.pedrogomez.bookaf.application.fakes;

import dev.pedrogomez.bookaf.application.port.out.MarketDataFeed;

public final class FakeMarketDataFeed implements MarketDataFeed {

    private boolean enabled = true;
    private int reseeds;

    @Override
    public void setLiquidityEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    @Override
    public boolean liquidityEnabled() {
        return enabled;
    }

    @Override
    public void reseed() {
        reseeds++;
    }

    public int reseeds() {
        return reseeds;
    }
}
