package dev.pedrogomez.bookaf.application.port.out;

import dev.pedrogomez.bookaf.domain.book.OrderBook;
import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Ticker;

import java.util.List;
import java.util.Map;

public interface OrderBookRepository {

    /**
     * Libro del ticker con sus órdenes en reposo. Los cambios solo persisten al llamar a {@link #save}.
     *
     * @throws dev.pedrogomez.bookaf.domain.book.UnknownTickerException si el ticker no cotiza
     */
    OrderBook load(Ticker ticker);

    void save(OrderBook book);

    /** Tickers que cotizan, en orden alfabético. */
    List<Ticker> tickers();

    /** Sustituye todos los libros por libros vacíos con el precio de apertura como último precio. */
    void resetAll(Map<Ticker, Price> openingPrices);
}
