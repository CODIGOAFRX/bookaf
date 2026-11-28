package dev.pedrogomez.bookaf.adapter.out.jpa;

import dev.pedrogomez.bookaf.application.port.in.OrderView;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderResult;
import dev.pedrogomez.bookaf.application.port.in.TradeView;
import dev.pedrogomez.bookaf.domain.order.CancelReason;
import dev.pedrogomez.bookaf.domain.order.OrderStatus;
import dev.pedrogomez.bookaf.domain.order.OrderType;
import dev.pedrogomez.bookaf.domain.order.Side;
import dev.pedrogomez.bookaf.domain.order.TimeInForce;
import dev.pedrogomez.bookaf.domain.shared.AccountId;
import dev.pedrogomez.bookaf.domain.shared.Money;
import dev.pedrogomez.bookaf.domain.shared.OrderId;
import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Quantity;
import dev.pedrogomez.bookaf.domain.shared.Ticker;
import dev.pedrogomez.bookaf.domain.shared.TradeId;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Formato JSON propio del adaptador para guardar un {@link SubmitOrderResult} en {@code idempotency_keys.result}.
 * Solo usa strings y enteros (los importes van como string decimal), así no depende de cómo serialice Jackson los
 * value objects del dominio.
 */
final class SubmitOrderResultJson {

    record OrderJson(String id, String accountId, String ticker, String side, String type, String tif,
                     String limitPrice, long original, long filled, long remaining, String status,
                     String cancelReason, long sequence, String acceptedAt) {
    }

    record TradeJson(String id, String ticker, String price, long quantity, String notional, String buyOrderId,
                     String sellOrderId, String buyAccount, String sellAccount, String aggressor, String executedAt,
                     long sequence) {
    }

    record ResultJson(OrderJson order, List<TradeJson> trades, boolean replayed, boolean haltTriggered) {
    }

    private final JsonMapper mapper;

    SubmitOrderResultJson(JsonMapper mapper) {
        this.mapper = mapper;
    }

    String write(SubmitOrderResult result) {
        OrderView o = result.order();
        OrderJson order = new OrderJson(o.id().value(), o.accountId().value(), o.ticker().symbol(), o.side().name(),
                o.type().name(), o.tif().name(), o.limitPrice().map(Price::toString).orElse(null),
                o.original().units(), o.filled().units(), o.remaining().units(), o.status().name(),
                o.cancelReason().map(Enum::name).orElse(null), o.sequence(), o.acceptedAt().toString());
        List<TradeJson> trades = result.trades().stream()
                .map(t -> new TradeJson(t.id().value(), t.ticker().symbol(), t.price().toString(),
                        t.quantity().units(), t.notional().toString(), t.buyOrderId().value(),
                        t.sellOrderId().value(), t.buyAccount().value(), t.sellAccount().value(),
                        t.aggressor().name(), t.executedAt().toString(), t.sequence()))
                .toList();
        return mapper.writeValueAsString(new ResultJson(order, trades, result.replayed(), result.haltTriggered()));
    }

    SubmitOrderResult read(String json) {
        ResultJson r = mapper.readValue(json, ResultJson.class);
        OrderJson o = r.order();
        OrderView order = new OrderView(OrderId.of(o.id()), AccountId.of(o.accountId()), Ticker.of(o.ticker()),
                Side.valueOf(o.side()), OrderType.valueOf(o.type()), TimeInForce.valueOf(o.tif()),
                Optional.ofNullable(o.limitPrice()).map(Price::of), new Quantity(o.original()),
                new Quantity(o.filled()), new Quantity(o.remaining()), OrderStatus.valueOf(o.status()),
                Optional.ofNullable(o.cancelReason()).map(CancelReason::valueOf), o.sequence(),
                Instant.parse(o.acceptedAt()));
        List<TradeView> trades = r.trades().stream()
                .map(t -> new TradeView(TradeId.of(t.id()), Ticker.of(t.ticker()), Price.of(t.price()),
                        new Quantity(t.quantity()), Money.of(t.notional()), OrderId.of(t.buyOrderId()),
                        OrderId.of(t.sellOrderId()), AccountId.of(t.buyAccount()), AccountId.of(t.sellAccount()),
                        Side.valueOf(t.aggressor()), Instant.parse(t.executedAt()), t.sequence()))
                .toList();
        return new SubmitOrderResult(order, trades, r.replayed(), r.haltTriggered());
    }
}
