package dev.pedrogomez.bookaf.domain.event;

import dev.pedrogomez.bookaf.domain.book.Trade;
import dev.pedrogomez.bookaf.domain.order.CancelReason;
import dev.pedrogomez.bookaf.domain.order.OrderType;
import dev.pedrogomez.bookaf.domain.order.Side;
import dev.pedrogomez.bookaf.domain.order.TimeInForce;
import dev.pedrogomez.bookaf.domain.risk.RiskRejection;
import dev.pedrogomez.bookaf.domain.shared.AccountId;
import dev.pedrogomez.bookaf.domain.shared.EntryId;
import dev.pedrogomez.bookaf.domain.shared.OrderId;
import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Quantity;
import dev.pedrogomez.bookaf.domain.shared.Ticker;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/** Hechos del dominio. La aplicación los traduce a sobres de evento. */
public sealed interface DomainEvent {

    Instant occurredAt();

    record OrderAccepted(OrderId orderId, AccountId accountId, Ticker ticker, Side side, OrderType type,
                         TimeInForce tif, Quantity quantity, Optional<Price> limitPrice, Instant occurredAt)
            implements DomainEvent {
        public OrderAccepted {
            Objects.requireNonNull(orderId, "orderId");
            Objects.requireNonNull(limitPrice, "limitPrice");
            Objects.requireNonNull(occurredAt, "occurredAt");
        }
    }

    record OrderRejected(OrderId orderId, AccountId accountId, Ticker ticker, RiskRejection reason, String detail,
                         Instant occurredAt) implements DomainEvent {
        public OrderRejected {
            Objects.requireNonNull(orderId, "orderId");
            Objects.requireNonNull(reason, "reason");
            Objects.requireNonNull(occurredAt, "occurredAt");
        }
    }

    record OrderCancelled(OrderId orderId, AccountId accountId, Ticker ticker, CancelReason reason, Quantity filled,
                          Quantity cancelled, Instant occurredAt) implements DomainEvent {
        public OrderCancelled {
            Objects.requireNonNull(orderId, "orderId");
            Objects.requireNonNull(reason, "reason");
            Objects.requireNonNull(occurredAt, "occurredAt");
        }
    }

    record TradeExecuted(Trade trade, Instant occurredAt) implements DomainEvent {
        public TradeExecuted {
            Objects.requireNonNull(trade, "trade");
            Objects.requireNonNull(occurredAt, "occurredAt");
        }
    }

    record MarketHalted(Ticker ticker, Instant until, Optional<Price> referencePrice, Optional<Price> triggerPrice,
                        Instant occurredAt) implements DomainEvent {
        public MarketHalted {
            Objects.requireNonNull(ticker, "ticker");
            Objects.requireNonNull(until, "until");
            Objects.requireNonNull(referencePrice, "referencePrice");
            Objects.requireNonNull(triggerPrice, "triggerPrice");
            Objects.requireNonNull(occurredAt, "occurredAt");
        }
    }

    record MarketResumed(Ticker ticker, Optional<Price> referencePrice, Instant occurredAt) implements DomainEvent {
        public MarketResumed {
            Objects.requireNonNull(ticker, "ticker");
            Objects.requireNonNull(referencePrice, "referencePrice");
            Objects.requireNonNull(occurredAt, "occurredAt");
        }
    }

    record LedgerEntryPosted(EntryId entryId, long sequence, Instant occurredAt) implements DomainEvent {
        public LedgerEntryPosted {
            Objects.requireNonNull(entryId, "entryId");
            Objects.requireNonNull(occurredAt, "occurredAt");
        }
    }
}
