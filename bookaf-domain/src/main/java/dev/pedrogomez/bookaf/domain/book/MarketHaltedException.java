package dev.pedrogomez.bookaf.domain.book;

import dev.pedrogomez.bookaf.domain.shared.DomainException;
import dev.pedrogomez.bookaf.domain.shared.Ticker;

import java.time.Instant;
import java.util.Optional;

public class MarketHaltedException extends DomainException {

    public static final String CODE = "MARKET_HALTED";

    private final Ticker ticker;
    private final Instant haltedUntil;

    public MarketHaltedException(Ticker ticker, Optional<Instant> haltedUntil) {
        super(CODE, "El mercado de " + ticker + " está detenido"
                + haltedUntil.map(until -> " hasta " + until).orElse(""));
        this.ticker = ticker;
        this.haltedUntil = haltedUntil.orElse(null);
    }

    public Ticker ticker() {
        return ticker;
    }

    public Optional<Instant> haltedUntil() {
        return Optional.ofNullable(haltedUntil);
    }
}
