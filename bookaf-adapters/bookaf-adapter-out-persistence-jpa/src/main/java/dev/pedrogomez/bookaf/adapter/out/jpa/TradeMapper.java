package dev.pedrogomez.bookaf.adapter.out.jpa;

import dev.pedrogomez.bookaf.adapter.out.jpa.entity.TradeEntity;
import dev.pedrogomez.bookaf.domain.book.Trade;
import dev.pedrogomez.bookaf.domain.order.Side;
import dev.pedrogomez.bookaf.domain.shared.AccountId;
import dev.pedrogomez.bookaf.domain.shared.OrderId;
import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Quantity;
import dev.pedrogomez.bookaf.domain.shared.Ticker;
import dev.pedrogomez.bookaf.domain.shared.TradeId;

/** Traducción entre {@link Trade} (dominio) y {@link TradeEntity} (JPA). */
final class TradeMapper {

    private TradeMapper() {
    }

    static TradeEntity toEntity(Trade t) {
        return new TradeEntity(t.id().value(), t.sequence(), t.ticker().symbol(), t.price().value(),
                t.quantity().units(), t.buyOrderId().value(), t.sellOrderId().value(), t.buyAccount().value(),
                t.sellAccount().value(), t.aggressor().name(), t.executedAt());
    }

    static Trade toDomain(TradeEntity e) {
        return new Trade(TradeId.of(e.getId()), Ticker.of(e.getTicker()), Price.of(e.getPrice()),
                Quantity.of(e.getQuantity()), OrderId.of(e.getBuyOrderId()), OrderId.of(e.getSellOrderId()),
                AccountId.of(e.getBuyAccountId()), AccountId.of(e.getSellAccountId()), Side.valueOf(e.getAggressor()),
                e.getExecutedAt(), e.getSequence());
    }
}
