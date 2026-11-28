package dev.pedrogomez.bookaf.application.service;

import dev.pedrogomez.bookaf.application.port.in.AccountView;
import dev.pedrogomez.bookaf.application.port.in.GetLedgerAuditUseCase;
import dev.pedrogomez.bookaf.application.port.in.GetOrderBookUseCase;
import dev.pedrogomez.bookaf.application.port.in.OrderView;
import dev.pedrogomez.bookaf.application.port.in.TradeView;
import dev.pedrogomez.bookaf.application.port.out.AccountRepository;
import dev.pedrogomez.bookaf.application.port.out.ClockPort;
import dev.pedrogomez.bookaf.application.port.out.LedgerRepository;
import dev.pedrogomez.bookaf.application.port.out.OrderBookRepository;
import dev.pedrogomez.bookaf.application.port.out.TradeRepository;
import dev.pedrogomez.bookaf.domain.book.BookSnapshot;
import dev.pedrogomez.bookaf.domain.ledger.IntegrityReport;
import dev.pedrogomez.bookaf.domain.ledger.JournalEntry;
import dev.pedrogomez.bookaf.domain.shared.OrderId;
import dev.pedrogomez.bookaf.domain.shared.Ticker;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Consultas de solo lectura; no toman el sequencer. */
public final class QueryService implements GetOrderBookUseCase, GetLedgerAuditUseCase {

    public static final int MAX_LIMIT = 1_000;

    private final OrderBookRepository books;
    private final AccountRepository accounts;
    private final LedgerRepository ledger;
    private final TradeRepository trades;
    private final ClockPort clock;

    public QueryService(OrderBookRepository books, AccountRepository accounts, LedgerRepository ledger,
                        TradeRepository trades, ClockPort clock) {
        this.books = Objects.requireNonNull(books, "books");
        this.accounts = Objects.requireNonNull(accounts, "accounts");
        this.ledger = Objects.requireNonNull(ledger, "ledger");
        this.trades = Objects.requireNonNull(trades, "trades");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public BookSnapshot snapshot(Ticker ticker, int depth) {
        return books.load(ticker).snapshot(clamp(depth), clock.now());
    }

    @Override
    public List<Ticker> tickers() {
        return books.tickers();
    }

    @Override
    public Optional<OrderView> order(OrderId orderId) {
        Objects.requireNonNull(orderId, "orderId");
        for (Ticker ticker : books.tickers()) {
            Optional<OrderView> found = books.load(ticker).find(orderId).map(OrderView::from);
            if (found.isPresent()) {
                return found;
            }
        }
        return Optional.empty();
    }

    @Override
    public List<TradeView> recentTrades(Ticker ticker, int limit) {
        return trades.recent(ticker, clamp(limit)).stream().map(TradeView::from).toList();
    }

    @Override
    public List<JournalEntry> recentEntries(int limit) {
        return ledger.recent(clamp(limit));
    }

    @Override
    public IntegrityReport integrity() {
        return ledger.verify();
    }

    @Override
    public List<AccountView> accounts() {
        return accounts.all().stream().map(AccountView::from).toList();
    }

    private static int clamp(int value) {
        if (value < 0) {
            throw new IllegalArgumentException("El límite no puede ser negativo");
        }
        return Math.min(value, MAX_LIMIT);
    }
}
