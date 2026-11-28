package dev.pedrogomez.bookaf.application.service;

import dev.pedrogomez.bookaf.application.port.in.EventEnvelope;
import dev.pedrogomez.bookaf.application.port.in.MarketHousekeepingUseCase;
import dev.pedrogomez.bookaf.application.port.out.ClockPort;
import dev.pedrogomez.bookaf.application.port.out.EventPublisher;
import dev.pedrogomez.bookaf.application.port.out.OrderBookRepository;
import dev.pedrogomez.bookaf.application.port.out.TransactionRunner;
import dev.pedrogomez.bookaf.domain.book.OrderBook;
import dev.pedrogomez.bookaf.domain.breaker.BreakerTransition;
import dev.pedrogomez.bookaf.domain.shared.Ticker;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Publica las reanudaciones del breaker al vencer el cooldown sin esperar a una orden: en cada {@link #tick()}, con el
 * sequencer y en una transacción, consulta el estado de cada libro; si el breaker ha cambiado de estado guarda el libro
 * y publica la transición ({@code market.resumed}) y un {@code book.changed}. Si no hay cambios no escribe nada.
 */
public final class MarketHousekeepingService implements MarketHousekeepingUseCase {

    private final OrderBookRepository books;
    private final TransactionRunner tx;
    private final EventPublisher events;
    private final ClockPort clock;
    private final Sequencer sequencer;
    private final TradingConfig config;

    public MarketHousekeepingService(OrderBookRepository books, TransactionRunner tx, EventPublisher events,
                                     ClockPort clock, Sequencer sequencer, TradingConfig config) {
        this.books = Objects.requireNonNull(books, "books");
        this.tx = Objects.requireNonNull(tx, "tx");
        this.events = Objects.requireNonNull(events, "events");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.sequencer = Objects.requireNonNull(sequencer, "sequencer");
        this.config = Objects.requireNonNull(config, "config");
    }

    @Override
    public void tick() {
        sequencer.run(() -> tx.inTransaction(() -> {
            Instant now = clock.now();
            for (Ticker ticker : books.tickers()) {
                OrderBook book = books.load(ticker);
                book.status(now); // reanuda el breaker si venció el cooldown
                List<BreakerTransition> transitions = book.breaker().drainTransitions();
                if (transitions.isEmpty()) {
                    continue;
                }
                books.save(book);
                List<EventEnvelope> out = new ArrayList<>();
                transitions.forEach(t -> out.add(EventEnvelopes.breakerTransition(ticker, t)));
                out.add(EventEnvelopes.bookChanged(book.snapshot(config.bookDepth(), now), now));
                out.forEach(events::publish);
            }
            return null;
        }));
    }
}
