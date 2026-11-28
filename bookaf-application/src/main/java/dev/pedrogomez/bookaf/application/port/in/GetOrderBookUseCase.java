package dev.pedrogomez.bookaf.application.port.in;

import dev.pedrogomez.bookaf.domain.book.BookSnapshot;
import dev.pedrogomez.bookaf.domain.shared.OrderId;
import dev.pedrogomez.bookaf.domain.shared.Ticker;

import java.util.List;
import java.util.Optional;

public interface GetOrderBookUseCase {

    BookSnapshot snapshot(Ticker ticker, int depth);

    List<Ticker> tickers();

    /** Órdenes en reposo y terminadas recientes. */
    Optional<OrderView> order(OrderId orderId);

    /** Trades más recientes primero. */
    List<TradeView> recentTrades(Ticker ticker, int limit);
}
