package dev.pedrogomez.bookaf.application.port.in;

import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Ticker;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Resumen de una acción de caos.
 *
 * @param action      {@code flash-crash} o {@code burst}
 * @param lastPrice   último precio alcanzado tras la acción
 * @param targetPrice precio objetivo del flash crash (vacío en una ráfaga)
 * @param haltedUntil fin del halt si el ticker quedó detenido
 */
public record ChaosOutcome(String action, Ticker ticker, int ordersSubmitted, int ordersRejected, int trades,
                           boolean haltTriggered, Optional<Price> lastPrice, String detail,
                           Optional<Price> targetPrice, Optional<Instant> haltedUntil) {

    public ChaosOutcome {
        Objects.requireNonNull(action, "action");
        Objects.requireNonNull(ticker, "ticker");
        Objects.requireNonNull(lastPrice, "lastPrice");
        Objects.requireNonNull(detail, "detail");
        Objects.requireNonNull(targetPrice, "targetPrice");
        Objects.requireNonNull(haltedUntil, "haltedUntil");
    }

    /** Sin precio objetivo ni halt conocido (ráfagas). */
    public ChaosOutcome(String action, Ticker ticker, int ordersSubmitted, int ordersRejected, int trades,
                        boolean haltTriggered, Optional<Price> lastPrice, String detail) {
        this(action, ticker, ordersSubmitted, ordersRejected, trades, haltTriggered, lastPrice, detail,
                Optional.empty(), Optional.empty());
    }
}
