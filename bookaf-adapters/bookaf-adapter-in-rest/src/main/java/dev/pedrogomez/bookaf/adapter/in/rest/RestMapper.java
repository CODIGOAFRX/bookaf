package dev.pedrogomez.bookaf.adapter.in.rest;

import dev.pedrogomez.bookaf.adapter.in.rest.dto.AccountDto;
import dev.pedrogomez.bookaf.adapter.in.rest.dto.BookDto;
import dev.pedrogomez.bookaf.adapter.in.rest.dto.ChaosOutcomeDto;
import dev.pedrogomez.bookaf.adapter.in.rest.dto.IntegrityDto;
import dev.pedrogomez.bookaf.adapter.in.rest.dto.JournalEntryDto;
import dev.pedrogomez.bookaf.adapter.in.rest.dto.LevelDto;
import dev.pedrogomez.bookaf.adapter.in.rest.dto.OrderDto;
import dev.pedrogomez.bookaf.adapter.in.rest.dto.PostingDto;
import dev.pedrogomez.bookaf.adapter.in.rest.dto.SubmitOrderRequest;
import dev.pedrogomez.bookaf.adapter.in.rest.dto.SubmitOrderResponse;
import dev.pedrogomez.bookaf.adapter.in.rest.dto.TradeDto;
import dev.pedrogomez.bookaf.application.port.in.AccountView;
import dev.pedrogomez.bookaf.application.port.in.ChaosOutcome;
import dev.pedrogomez.bookaf.application.port.in.OrderView;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderCommand;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderResult;
import dev.pedrogomez.bookaf.application.port.in.TradeView;
import dev.pedrogomez.bookaf.domain.book.BookSnapshot;
import dev.pedrogomez.bookaf.domain.book.Level;
import dev.pedrogomez.bookaf.domain.ledger.IntegrityReport;
import dev.pedrogomez.bookaf.domain.ledger.JournalEntry;
import dev.pedrogomez.bookaf.domain.ledger.Posting;
import dev.pedrogomez.bookaf.domain.order.OrderType;
import dev.pedrogomez.bookaf.domain.order.Side;
import dev.pedrogomez.bookaf.domain.order.TimeInForce;
import dev.pedrogomez.bookaf.domain.shared.AccountId;
import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Quantity;
import dev.pedrogomez.bookaf.domain.shared.Ticker;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** Traducción entre los DTO de la API y el modelo de la aplicación. Importes siempre como string decimal. */
final class RestMapper {

    private RestMapper() {
    }

    // ------------------------------------------------------------------ entrada

    static SubmitOrderCommand toCommand(SubmitOrderRequest request, Optional<String> idempotencyKey) {
        Side side = parseEnum(Side.class, request.side(), "lado", "BUY o SELL");
        String rawType = request.type().trim().toUpperCase(Locale.ROOT);
        OrderType type;
        TimeInForce tif;
        switch (rawType) {
            case "IOC", "FOK" -> {
                type = OrderType.LIMIT;
                tif = TimeInForce.valueOf(rawType);
                if (request.tif() != null && !request.tif().isBlank()
                        && !request.tif().trim().equalsIgnoreCase(rawType)) {
                    throw new IllegalArgumentException("El tipo " + rawType + " ya fija el TIF; no indiques otro");
                }
            }
            default -> {
                type = parseEnum(OrderType.class, rawType, "tipo", "LIMIT, MARKET, IOC o FOK");
                tif = request.tif() == null || request.tif().isBlank()
                        ? (type == OrderType.MARKET ? TimeInForce.IOC : TimeInForce.GTC)
                        : parseEnum(TimeInForce.class, request.tif(), "TIF", "GTC, IOC o FOK");
            }
        }
        Optional<Price> price = request.price() == null || request.price().isBlank()
                ? Optional.empty() : Optional.of(Price.of(request.price()));
        return new SubmitOrderCommand(idempotencyKey, AccountId.of(request.accountId().trim()),
                Ticker.of(request.ticker().trim().toUpperCase(Locale.ROOT)), side, type, tif,
                Quantity.of(request.quantity()), price);
    }

    static Ticker ticker(String raw) {
        return Ticker.of(raw.trim().toUpperCase(Locale.ROOT));
    }

    static <E extends Enum<E>> E parseEnum(Class<E> type, String raw, String field, String allowed) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Falta el " + field + " (" + allowed + ")");
        }
        try {
            return Enum.valueOf(type, raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Valor de " + field + " no válido: «" + raw + "» (" + allowed + ")");
        }
    }

    // ------------------------------------------------------------------ salida

    static SubmitOrderResponse toDto(SubmitOrderResult result) {
        return new SubmitOrderResponse(toDto(result.order()), result.trades().stream().map(RestMapper::toDto).toList(),
                result.replayed(), result.haltTriggered());
    }

    static OrderDto toDto(OrderView o) {
        return new OrderDto(o.id().value(), o.accountId().value(), o.ticker().symbol(), o.side().name(),
                o.type().name(), o.tif().name(), o.limitPrice().map(Price::toString).orElse(null),
                o.original().units(), o.filled().units(), o.remaining().units(), o.status().name(),
                o.cancelReason().map(Enum::name).orElse(null), o.sequence(), String.valueOf(o.acceptedAt()));
    }

    static TradeDto toDto(TradeView t) {
        return new TradeDto(t.id().value(), t.ticker().symbol(), t.price().toString(), t.quantity().units(),
                t.notional().toString(), t.buyOrderId().value(), t.sellOrderId().value(), t.buyAccount().value(),
                t.sellAccount().value(), t.aggressor().name(), t.executedAt().toString(), t.sequence());
    }

    static BookDto toDto(BookSnapshot s) {
        return new BookDto(s.ticker().symbol(), levels(s.bids()), levels(s.asks()),
                s.lastPrice().map(Price::toString).orElse(null), s.spread().map(Object::toString).orElse(null),
                s.status().name(), s.haltedUntil().map(Object::toString).orElse(null));
    }

    private static List<LevelDto> levels(List<Level> levels) {
        return levels.stream().map(l -> new LevelDto(l.price().toString(), l.total().units(), l.orders())).toList();
    }

    static AccountDto toDto(AccountView a) {
        return new AccountDto(a.id().value(), a.displayName(), a.cash().toString(), a.availableCash().toString(),
                a.openExposure().toString(), a.maxExposure().toString(), byTicker(a.positions()),
                byTicker(a.availableShares()), a.openReservations(), a.marketMaker());
    }

    private static Map<String, Long> byTicker(Map<Ticker, Long> values) {
        Map<String, Long> out = new LinkedHashMap<>();
        values.forEach((ticker, units) -> out.put(ticker.symbol(), units));
        return out;
    }

    static JournalEntryDto toDto(JournalEntry e) {
        return new JournalEntryDto(e.id().value(), e.sequence(), e.postedAt().toString(), e.kind().name(),
                e.description(), e.tradeId().map(id -> id.value()).orElse(null),
                e.postings().stream().map(RestMapper::toDto).toList(), e.previousHash(), e.hash());
    }

    static PostingDto toDto(Posting p) {
        return new PostingDto(p.account().canonical(), p.account().owner().value(), p.account().kind().name(),
                p.asset(), p.direction().name(), p.amount().toPlainString());
    }

    static IntegrityDto toDto(IntegrityReport r) {
        return new IntegrityDto(r.ok(), r.balanced(), r.chainIntact(), plain(r.totalDebits()),
                plain(r.totalCredits()), r.entries(), r.firstBrokenSequence().orElse(null));
    }

    private static Map<String, String> plain(Map<String, BigDecimal> values) {
        Map<String, String> out = new LinkedHashMap<>();
        values.forEach((asset, amount) -> out.put(asset, amount.toPlainString()));
        return out;
    }

    static ChaosOutcomeDto toDto(ChaosOutcome c) {
        return new ChaosOutcomeDto(c.action(), c.ticker().symbol(), c.ordersSubmitted(), c.ordersRejected(),
                c.trades(), c.haltTriggered(), c.lastPrice().map(Price::toString).orElse(null),
                c.targetPrice().map(Price::toString).orElse(null), c.haltedUntil().map(Object::toString).orElse(null),
                c.detail());
    }
}
