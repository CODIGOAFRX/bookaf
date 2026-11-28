package dev.pedrogomez.bookaf.application.port.out;

import dev.pedrogomez.bookaf.domain.book.Trade;
import dev.pedrogomez.bookaf.domain.shared.Ticker;

import java.util.List;

public interface TradeRepository {

    void saveAll(List<Trade> trades);

    /** Trades del ticker, más recientes primero (por {@code sequence}). */
    List<Trade> recent(Ticker ticker, int limit);

    void reset();
}
