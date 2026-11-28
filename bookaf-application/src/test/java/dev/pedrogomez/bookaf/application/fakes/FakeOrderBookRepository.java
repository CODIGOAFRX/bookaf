package dev.pedrogomez.bookaf.application.fakes;

import dev.pedrogomez.bookaf.application.port.out.OrderBookRepository;
import dev.pedrogomez.bookaf.domain.book.OrderBook;
import dev.pedrogomez.bookaf.domain.book.UnknownTickerException;
import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Ticker;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Guarda copias profundas: lo cargado no cambia lo guardado hasta {@link #save}. */
public final class FakeOrderBookRepository implements OrderBookRepository, TxParticipant {

    private Map<Ticker, OrderBook> books = new TreeMap<>();

    @Override
    public OrderBook load(Ticker ticker) {
        OrderBook book = books.get(ticker);
        if (book == null) {
            throw new UnknownTickerException(ticker);
        }
        return book.copy();
    }

    @Override
    public void save(OrderBook book) {
        if (!books.containsKey(book.ticker())) {
            throw new UnknownTickerException(book.ticker());
        }
        books.put(book.ticker(), book.copy());
    }

    @Override
    public List<Ticker> tickers() {
        return List.copyOf(books.keySet());
    }

    @Override
    public void resetAll(Map<Ticker, Price> openingPrices) {
        books = new TreeMap<>();
        openingPrices.forEach((ticker, price) -> books.put(ticker, OrderBook.opening(ticker, price)));
    }

    @Override
    public Object snapshot() {
        return new TreeMap<>(books);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void restore(Object snapshot) {
        books = (Map<Ticker, OrderBook>) snapshot;
    }
}
