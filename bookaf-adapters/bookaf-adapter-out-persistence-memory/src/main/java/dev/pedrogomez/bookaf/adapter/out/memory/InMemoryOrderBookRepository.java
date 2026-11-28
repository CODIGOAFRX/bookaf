package dev.pedrogomez.bookaf.adapter.out.memory;

import dev.pedrogomez.bookaf.application.port.out.OrderBookRepository;
import dev.pedrogomez.bookaf.domain.book.OrderBook;
import dev.pedrogomez.bookaf.domain.book.UnknownTickerException;
import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Ticker;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Libros en memoria. {@link #load} devuelve una copia profunda: los cambios solo cuentan al llamar a {@link #save}
 * (y, dentro de una transacción, al confirmarla).
 */
public final class InMemoryOrderBookRepository implements OrderBookRepository {

    private final InMemoryTransactionRunner tx;
    private final TransactionalMap<Ticker, OrderBook> books;

    public InMemoryOrderBookRepository(InMemoryTransactionRunner tx) {
        this.tx = Objects.requireNonNull(tx, "tx");
        this.books = new TransactionalMap<>(tx, OrderBook::copy);
    }

    @Override
    public OrderBook load(Ticker ticker) {
        Objects.requireNonNull(ticker, "ticker");
        return books.get(ticker).orElseThrow(() -> new UnknownTickerException(ticker));
    }

    @Override
    public void save(OrderBook book) {
        Objects.requireNonNull(book, "book");
        tx.inTransaction(() -> {
            if (!books.containsKey(book.ticker())) {
                throw new UnknownTickerException(book.ticker());
            }
            books.put(book.ticker(), book);
            return null;
        });
    }

    @Override
    public List<Ticker> tickers() {
        return books.keys();
    }

    @Override
    public void resetAll(Map<Ticker, Price> openingPrices) {
        Objects.requireNonNull(openingPrices, "openingPrices");
        tx.inTransaction(() -> {
            books.clear();
            openingPrices.forEach((ticker, price) -> books.put(ticker, OrderBook.opening(ticker, price)));
            return null;
        });
    }
}
