package dev.pedrogomez.bookaf.application.service;

import dev.pedrogomez.bookaf.domain.shared.Ticker;
import dev.pedrogomez.bookaf.domain.breaker.BreakerTransition;
import dev.pedrogomez.bookaf.application.port.in.ChaosOutcome;
import dev.pedrogomez.bookaf.application.port.in.EventEnvelope;
import dev.pedrogomez.bookaf.domain.book.BookSnapshot;
import dev.pedrogomez.bookaf.domain.book.Level;
import dev.pedrogomez.bookaf.domain.book.Trade;
import dev.pedrogomez.bookaf.domain.event.DomainEvent;
import dev.pedrogomez.bookaf.domain.event.DomainEvent.LedgerEntryPosted;
import dev.pedrogomez.bookaf.domain.event.DomainEvent.MarketHalted;
import dev.pedrogomez.bookaf.domain.event.DomainEvent.MarketResumed;
import dev.pedrogomez.bookaf.domain.event.DomainEvent.OrderAccepted;
import dev.pedrogomez.bookaf.domain.event.DomainEvent.OrderCancelled;
import dev.pedrogomez.bookaf.domain.event.DomainEvent.OrderRejected;
import dev.pedrogomez.bookaf.domain.event.DomainEvent.TradeExecuted;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Traducción de eventos de dominio y estados a {@link EventEnvelope}. Importes como string decimal. */
public final class EventEnvelopes {

    private EventEnvelopes() {
    }

    public static EventEnvelope of(DomainEvent event) {
        Map<String, Object> p = new LinkedHashMap<>();
        String type = switch (event) {
            case OrderAccepted e -> {
                p.put("orderId", e.orderId().value());
                p.put("accountId", e.accountId().value());
                p.put("ticker", e.ticker().symbol());
                p.put("side", e.side().name());
                p.put("type", e.type().name());
                p.put("tif", e.tif().name());
                p.put("quantity", e.quantity().units());
                e.limitPrice().ifPresent(price -> p.put("limitPrice", price.toString()));
                yield EventEnvelope.ORDER_ACCEPTED;
            }
            case OrderRejected e -> {
                p.put("orderId", e.orderId().value());
                p.put("accountId", e.accountId().value());
                p.put("ticker", e.ticker().symbol());
                p.put("reason", e.reason().name());
                p.put("detail", e.detail());
                yield EventEnvelope.ORDER_REJECTED;
            }
            case OrderCancelled e -> {
                p.put("orderId", e.orderId().value());
                p.put("accountId", e.accountId().value());
                p.put("ticker", e.ticker().symbol());
                p.put("reason", e.reason().name());
                p.put("filled", e.filled().units());
                p.put("cancelled", e.cancelled().units());
                yield EventEnvelope.ORDER_CANCELLED;
            }
            case TradeExecuted e -> {
                p.putAll(tradePayload(e.trade()));
                yield EventEnvelope.TRADE_EXECUTED;
            }
            case MarketHalted e -> {
                p.put("ticker", e.ticker().symbol());
                p.put("until", e.until().toString());
                e.referencePrice().ifPresent(price -> p.put("referencePrice", price.toString()));
                e.triggerPrice().ifPresent(price -> p.put("triggerPrice", price.toString()));
                yield EventEnvelope.MARKET_HALTED;
            }
            case MarketResumed e -> {
                p.put("ticker", e.ticker().symbol());
                e.referencePrice().ifPresent(price -> p.put("referencePrice", price.toString()));
                yield EventEnvelope.MARKET_RESUMED;
            }
            case LedgerEntryPosted e -> {
                p.put("entryId", e.entryId().value());
                p.put("sequence", e.sequence());
                yield EventEnvelope.LEDGER_POSTED;
            }
        };
        return envelope(type, event.occurredAt(), p);
    }

    public static EventEnvelope bookChanged(BookSnapshot snapshot, Instant at) {
        return envelope(EventEnvelope.BOOK_CHANGED, at, snapshotPayload(snapshot));
    }

    public static EventEnvelope chaosApplied(ChaosOutcome outcome, Instant at) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("action", outcome.action());
        p.put("ticker", outcome.ticker().symbol());
        p.put("ordersSubmitted", outcome.ordersSubmitted());
        p.put("ordersRejected", outcome.ordersRejected());
        p.put("trades", outcome.trades());
        p.put("haltTriggered", outcome.haltTriggered());
        outcome.lastPrice().ifPresent(price -> p.put("lastPrice", price.toString()));
        outcome.targetPrice().ifPresent(price -> p.put("targetPrice", price.toString()));
        outcome.haltedUntil().ifPresent(until -> p.put("haltedUntil", until.toString()));
        p.put("detail", outcome.detail());
        return envelope(EventEnvelope.CHAOS_APPLIED, at, p);
    }

    /** {@code market.halted} o {@code market.resumed} a partir de una transición del breaker. */
    public static EventEnvelope breakerTransition(Ticker ticker, BreakerTransition t) {
        DomainEvent event = t.isHalt()
                ? new DomainEvent.MarketHalted(ticker, t.haltedUntil().orElseThrow(), t.referencePrice(),
                t.triggerPrice(), t.at())
                : new DomainEvent.MarketResumed(ticker, t.referencePrice(), t.at());
        return of(event);
    }

    public static EventEnvelope demoReset(int accounts, int entries, Instant at) {
        return envelope(EventEnvelope.DEMO_RESET, at, Map.of("accounts", accounts, "entries", entries));
    }

    public static Map<String, Object> tradePayload(Trade trade) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("tradeId", trade.id().value());
        p.put("ticker", trade.ticker().symbol());
        p.put("price", trade.price().toString());
        p.put("quantity", trade.quantity().units());
        p.put("notional", trade.notional().toString());
        p.put("buyOrderId", trade.buyOrderId().value());
        p.put("sellOrderId", trade.sellOrderId().value());
        p.put("buyAccount", trade.buyAccount().value());
        p.put("sellAccount", trade.sellAccount().value());
        p.put("aggressor", trade.aggressor().name());
        p.put("executedAt", trade.executedAt().toString());
        p.put("sequence", trade.sequence());
        return p;
    }

    public static Map<String, Object> snapshotPayload(BookSnapshot snapshot) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("ticker", snapshot.ticker().symbol());
        p.put("bids", levels(snapshot.bids()));
        p.put("asks", levels(snapshot.asks()));
        snapshot.lastPrice().ifPresent(price -> p.put("lastPrice", price.toString()));
        snapshot.spread().ifPresent(spread -> p.put("spread", spread.toString()));
        p.put("status", snapshot.status().name());
        snapshot.haltedUntil().ifPresent(until -> p.put("haltedUntil", until.toString()));
        return p;
    }

    private static List<Object> levels(List<Level> levels) {
        return levels.stream()
                .<Object>map(level -> Map.of(
                        "price", level.price().toString(),
                        "quantity", level.total().units(),
                        "orders", level.orders()))
                .toList();
    }

    private static EventEnvelope envelope(String type, Instant at, Map<String, Object> payload) {
        return new EventEnvelope(UUID.randomUUID().toString(), type, at, payload);
    }
}
