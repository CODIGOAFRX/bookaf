package dev.pedrogomez.bookaf.domain.book;

import dev.pedrogomez.bookaf.domain.shared.DomainException;
import dev.pedrogomez.bookaf.domain.shared.Ticker;

/** El ticker no cotiza (no hay libro para él). */
public class UnknownTickerException extends DomainException {

    public static final String CODE = "UNKNOWN_TICKER";

    private final Ticker ticker;

    public UnknownTickerException(Ticker ticker) {
        super(CODE, "No existe libro para el ticker " + ticker);
        this.ticker = ticker;
    }

    public Ticker ticker() {
        return ticker;
    }
}
