package dev.pedrogomez.bookaf.application.port.in;

import dev.pedrogomez.bookaf.domain.book.Trade;
import dev.pedrogomez.bookaf.domain.order.Side;
import dev.pedrogomez.bookaf.domain.shared.AccountId;
import dev.pedrogomez.bookaf.domain.shared.Money;
import dev.pedrogomez.bookaf.domain.shared.OrderId;
import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Quantity;
import dev.pedrogomez.bookaf.domain.shared.Ticker;
import dev.pedrogomez.bookaf.domain.shared.TradeId;

import java.time.Instant;

public record TradeView(TradeId id, Ticker ticker, Price price, Quantity quantity, Money notional,
                        OrderId buyOrderId, OrderId sellOrderId, AccountId buyAccount, AccountId sellAccount,
                        Side aggressor, Instant executedAt, long sequence) {

    public static TradeView from(Trade trade) {
        return new TradeView(trade.id(), trade.ticker(), trade.price(), trade.quantity(), trade.notional(),
                trade.buyOrderId(), trade.sellOrderId(), trade.buyAccount(), trade.sellAccount(), trade.aggressor(),
                trade.executedAt(), trade.sequence());
    }
}
