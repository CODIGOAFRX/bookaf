package dev.pedrogomez.bookaf.domain.book;

import dev.pedrogomez.bookaf.domain.breaker.MarketStatus;
import dev.pedrogomez.bookaf.domain.shared.Money;
import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Ticker;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Foto inmutable del libro. Bids de mejor a peor (descendente), asks de mejor a peor (ascendente). */
public record BookSnapshot(Ticker ticker, List<Level> bids, List<Level> asks, Optional<Price> lastPrice,
                           Optional<Money> spread, MarketStatus status, Optional<Instant> haltedUntil) {

    public BookSnapshot {
        Objects.requireNonNull(ticker, "ticker");
        bids = List.copyOf(bids);
        asks = List.copyOf(asks);
        Objects.requireNonNull(lastPrice, "lastPrice");
        Objects.requireNonNull(spread, "spread");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(haltedUntil, "haltedUntil");
    }
}
