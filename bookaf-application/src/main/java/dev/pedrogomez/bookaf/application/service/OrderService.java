package dev.pedrogomez.bookaf.application.service;

import dev.pedrogomez.bookaf.application.port.in.AccountNotFoundException;
import dev.pedrogomez.bookaf.application.port.in.CancelOrderUseCase;
import dev.pedrogomez.bookaf.application.port.in.EventEnvelope;
import dev.pedrogomez.bookaf.application.port.in.IdempotencyConflictException;
import dev.pedrogomez.bookaf.application.port.in.NotOrderOwnerException;
import dev.pedrogomez.bookaf.application.port.in.OrderRejectedException;
import dev.pedrogomez.bookaf.application.port.in.OrderView;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderCommand;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderResult;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderUseCase;
import dev.pedrogomez.bookaf.application.port.in.TradeView;
import dev.pedrogomez.bookaf.application.port.out.AccountRepository;
import dev.pedrogomez.bookaf.application.port.out.ClockPort;
import dev.pedrogomez.bookaf.application.port.out.EventPublisher;
import dev.pedrogomez.bookaf.application.port.out.IdempotencyStore;
import dev.pedrogomez.bookaf.application.port.out.LedgerRepository;
import dev.pedrogomez.bookaf.application.port.out.OrderBookRepository;
import dev.pedrogomez.bookaf.application.port.out.SequencePort;
import dev.pedrogomez.bookaf.application.port.out.StoredResult;
import dev.pedrogomez.bookaf.application.port.out.TradeRepository;
import dev.pedrogomez.bookaf.application.port.out.TransactionRunner;
import dev.pedrogomez.bookaf.domain.account.Account;
import dev.pedrogomez.bookaf.domain.book.MarketHaltedException;
import dev.pedrogomez.bookaf.domain.book.MatchResult;
import dev.pedrogomez.bookaf.domain.book.OrderBook;
import dev.pedrogomez.bookaf.domain.book.Trade;
import dev.pedrogomez.bookaf.domain.breaker.BreakerTransition;
import dev.pedrogomez.bookaf.domain.breaker.MarketStatus;
import dev.pedrogomez.bookaf.domain.event.DomainEvent;
import dev.pedrogomez.bookaf.domain.ledger.JournalEntry;
import dev.pedrogomez.bookaf.domain.ledger.Posting;
import dev.pedrogomez.bookaf.domain.ledger.TradeSettlement;
import dev.pedrogomez.bookaf.domain.order.InvalidOrderException;
import dev.pedrogomez.bookaf.domain.order.Order;
import dev.pedrogomez.bookaf.domain.order.OrderNotFoundException;
import dev.pedrogomez.bookaf.domain.order.OrderStatus;
import dev.pedrogomez.bookaf.domain.order.OrderType;
import dev.pedrogomez.bookaf.domain.risk.PreTradeRiskPolicy;
import dev.pedrogomez.bookaf.domain.risk.RiskDecision;
import dev.pedrogomez.bookaf.domain.shared.AccountId;
import dev.pedrogomez.bookaf.domain.shared.OrderId;
import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Ticker;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Alta y cancelación de órdenes. Cada operación pasa por el {@link Sequencer} global y después por una
 * transacción: idempotencia → cuenta → riesgo → reserva → casado → asientos → saldos y reservas → persistencia → eventos.
 *
 * <p>Precio de referencia del riesgo: último precio del libro o, si no hay, el punto medio bid/ask. Con esa misma
 * referencia se fija el precio de protección de las MARKET. Las órdenes en reposo canceladas por auto-cruce
 * liberan su reserva y publican {@code order.cancelled}.
 */
public final class OrderService implements SubmitOrderUseCase, CancelOrderUseCase {

    private final OrderBookRepository books;
    private final AccountRepository accounts;
    private final LedgerRepository ledger;
    private final TradeRepository trades;
    private final IdempotencyStore idempotency;
    private final SequencePort sequences;
    private final TransactionRunner tx;
    private final EventPublisher events;
    private final ClockPort clock;
    private final Sequencer sequencer;
    private final TradingConfig config;
    private final PreTradeRiskPolicy risk = new PreTradeRiskPolicy();

    public OrderService(OrderBookRepository books, AccountRepository accounts, LedgerRepository ledger,
                        TradeRepository trades, IdempotencyStore idempotency, SequencePort sequences,
                        TransactionRunner tx, EventPublisher events, ClockPort clock, Sequencer sequencer,
                        TradingConfig config) {
        this.books = Objects.requireNonNull(books, "books");
        this.accounts = Objects.requireNonNull(accounts, "accounts");
        this.ledger = Objects.requireNonNull(ledger, "ledger");
        this.trades = Objects.requireNonNull(trades, "trades");
        this.idempotency = Objects.requireNonNull(idempotency, "idempotency");
        this.sequences = Objects.requireNonNull(sequences, "sequences");
        this.tx = Objects.requireNonNull(tx, "tx");
        this.events = Objects.requireNonNull(events, "events");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.sequencer = Objects.requireNonNull(sequencer, "sequencer");
        this.config = Objects.requireNonNull(config, "config");
    }

    /** El rechazo por riesgo se confirma (queda publicado) y se lanza después del commit. */
    private sealed interface Outcome {
        record Accepted(SubmitOrderResult result) implements Outcome {
        }

        record Rejected(OrderRejectedException exception) implements Outcome {
        }
    }

    @Override
    public SubmitOrderResult submit(SubmitOrderCommand command) {
        Objects.requireNonNull(command, "command");
        Outcome outcome = sequencer.execute(() -> tx.inTransaction(() -> doSubmit(command)));
        return switch (outcome) {
            case Outcome.Accepted accepted -> accepted.result();
            case Outcome.Rejected rejected -> throw rejected.exception();
        };
    }

    private Outcome doSubmit(SubmitOrderCommand command) {
        Instant now = clock.now();
        Optional<String> key = command.idempotencyKey();
        String fingerprint = key.isPresent() ? Fingerprints.of(command) : null;
        if (key.isPresent()) {
            Optional<StoredResult> stored = idempotency.find(key.get());
            if (stored.isPresent()) {
                if (!stored.get().fingerprint().equals(fingerprint)) {
                    throw new IdempotencyConflictException(key.get());
                }
                return new Outcome.Accepted(stored.get().result().asReplayed());
            }
        }

        Account account = accounts.find(command.accountId())
                .orElseThrow(() -> new AccountNotFoundException(command.accountId()));
        OrderBook book = books.load(command.ticker());
        if (book.status(now) == MarketStatus.HALTED) {
            throw new MarketHaltedException(book.ticker(), book.breaker().haltedUntil());
        }
        List<EventEnvelope> out = new ArrayList<>();
        drainBreaker(book, out);

        long sequence = sequences.next(SequencePort.ORDER);
        Optional<Price> reference = referencePrice(book);
        Order order = newOrder(command, sequence, now, reference, config.marketCollar());

        RiskDecision decision = risk.evaluate(order, account, reference, config.feeRate(), config.marketCollar());
        if (decision instanceof RiskDecision.Rejected rejected) {
            order.reject();
            book.recordClosed(order);
            books.save(book);
            out.add(EventEnvelopes.of(new DomainEvent.OrderRejected(order.id(), order.accountId(), order.ticker(),
                    rejected.reason(), rejected.detail(), now)));
            out.forEach(events::publish);
            return new Outcome.Rejected(new OrderRejectedException(rejected.reason(), rejected.detail(),
                    OrderView.from(order)));
        }
        account.reserve(((RiskDecision.Approved) decision).reservation());
        out.add(EventEnvelopes.of(new DomainEvent.OrderAccepted(order.id(), order.accountId(), order.ticker(),
                order.side(), order.type(), order.tif(), order.original(), order.limitPrice(), now)));

        Map<AccountId, Account> working = new LinkedHashMap<>();
        working.put(account.id(), account);

        MatchResult match = book.submit(order, now, () -> sequences.next(SequencePort.TRADE));
        for (Trade trade : match.trades()) {
            JournalEntry entry = ledger.append(TradeSettlement.entryFor(trade, config.feeRate(), config.houseAccount()));
            for (Posting posting : entry.postings()) {
                Account owner = workingAccount(working, posting.account().owner());
                if (owner != null) {
                    owner.apply(posting);
                }
            }
            out.add(EventEnvelopes.of(new DomainEvent.TradeExecuted(trade, now)));
            out.add(EventEnvelopes.of(new DomainEvent.LedgerEntryPosted(entry.id(), entry.sequence(), now)));
        }

        settleReservation(order, working, reference);
        for (Order maker : match.touchedMakers()) {
            settleReservation(maker, working, reference);
        }
        for (Order selfTrade : match.selfTradeCancelled()) {
            settleReservation(selfTrade, working, reference);
            out.add(cancelledEvent(selfTrade, now));
        }
        if (order.status() == OrderStatus.CANCELLED) {
            out.add(cancelledEvent(order, now));
        }
        drainBreaker(book, out);

        books.save(book);
        working.values().forEach(accounts::save);
        if (!match.trades().isEmpty()) {
            trades.saveAll(match.trades());
        }
        SubmitOrderResult result = new SubmitOrderResult(OrderView.from(order),
                match.trades().stream().map(TradeView::from).toList(), false, match.haltTriggered());
        if (key.isPresent()) {
            idempotency.save(key.get(), fingerprint, result);
        }
        out.add(EventEnvelopes.bookChanged(book.snapshot(config.bookDepth(), now), now));
        out.forEach(events::publish);
        return new Outcome.Accepted(result);
    }

    @Override
    public OrderView cancel(AccountId accountId, OrderId orderId) {
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(orderId, "orderId");
        return sequencer.execute(() -> tx.inTransaction(() -> doCancel(accountId, orderId)));
    }

    private OrderView doCancel(AccountId accountId, OrderId orderId) {
        Instant now = clock.now();
        OrderBook book = null;
        for (Ticker ticker : books.tickers()) {
            OrderBook candidate = books.load(ticker);
            if (candidate.find(orderId).filter(Order::isActive).isPresent()) {
                book = candidate;
                break;
            }
        }
        if (book == null) {
            throw new OrderNotFoundException(orderId);
        }
        Order resting = book.find(orderId).orElseThrow();
        if (!resting.accountId().equals(accountId)) {
            throw new NotOrderOwnerException(accountId, orderId);
        }
        List<EventEnvelope> out = new ArrayList<>();
        Order cancelled = book.cancel(orderId, now);
        drainBreaker(book, out);
        accounts.find(accountId).ifPresent(account -> {
            account.release(orderId);
            accounts.save(account);
        });
        books.save(book);
        out.add(cancelledEvent(cancelled, now));
        out.add(EventEnvelopes.bookChanged(book.snapshot(config.bookDepth(), now), now));
        out.forEach(events::publish);
        return OrderView.from(cancelled);
    }

    /** Una MARKET lleva precio de protección ref·(1±collar) si hay referencia; sin ella el riesgo la rechazará. */
    private static Order newOrder(SubmitOrderCommand command, long sequence, Instant now, Optional<Price> reference,
                                  BigDecimal collar) {
        OrderId id = OrderId.next(sequence);
        if (command.type() == OrderType.LIMIT) {
            Price limit = command.limitPrice().orElseThrow(() ->
                    new InvalidOrderException("Una orden LIMIT exige precio límite"));
            return Order.limit(id, command.accountId(), command.ticker(), command.side(), limit, command.quantity(),
                    command.tif(), sequence, now);
        }
        if (command.limitPrice().isPresent()) {
            throw new InvalidOrderException("Una orden MARKET no admite precio límite");
        }
        Optional<Price> protection = reference.map(ref -> PreTradeRiskPolicy.protectionPrice(command.side(), ref, collar));
        return Order.market(id, command.accountId(), command.ticker(), command.side(), command.quantity(),
                command.tif(), protection, sequence, now);
    }

    private static Optional<Price> referencePrice(OrderBook book) {
        return book.lastPrice().or(book::mid);
    }

    /** Orden viva: la reserva se recalcula sobre lo pendiente. Terminada: se libera. */
    private void settleReservation(Order order, Map<AccountId, Account> working, Optional<Price> reference) {
        Account owner = workingAccount(working, order.accountId());
        if (owner == null || owner.reservation(order.id()).isEmpty()) {
            return;
        }
        if (order.isActive()) {
            owner.adjustReservationAfterFill(risk.reservationFor(order, order.remaining(), reference,
                    config.feeRate(), config.marketCollar()));
        } else {
            owner.release(order.id());
        }
    }

    private Account workingAccount(Map<AccountId, Account> working, AccountId id) {
        Account account = working.get(id);
        if (account == null) {
            account = accounts.find(id).orElse(null);
            if (account != null) {
                working.put(id, account);
            }
        }
        return account;
    }

    private static EventEnvelope cancelledEvent(Order order, Instant now) {
        return EventEnvelopes.of(new DomainEvent.OrderCancelled(order.id(), order.accountId(), order.ticker(),
                order.cancelReason().orElseThrow(), order.filled(), order.remaining(), now));
    }

    private static void drainBreaker(OrderBook book, List<EventEnvelope> out) {
        for (BreakerTransition t : book.breaker().drainTransitions()) {
            DomainEvent event = t.isHalt()
                    ? new DomainEvent.MarketHalted(book.ticker(), t.haltedUntil().orElseThrow(), t.referencePrice(),
                    t.triggerPrice(), t.at())
                    : new DomainEvent.MarketResumed(book.ticker(), t.referencePrice(), t.at());
            out.add(EventEnvelopes.of(event));
        }
    }
}
