package dev.pedrogomez.bookaf.domain.book;

import dev.pedrogomez.bookaf.domain.ledger.DoubleEntryLedger;
import dev.pedrogomez.bookaf.domain.ledger.IntegrityReport;
import dev.pedrogomez.bookaf.domain.ledger.TradeSettlement;
import dev.pedrogomez.bookaf.domain.order.Order;
import dev.pedrogomez.bookaf.domain.order.OrderType;
import dev.pedrogomez.bookaf.domain.order.Side;
import dev.pedrogomez.bookaf.domain.order.TimeInForce;
import dev.pedrogomez.bookaf.domain.shared.AccountId;
import dev.pedrogomez.bookaf.domain.shared.OrderId;
import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Quantity;
import dev.pedrogomez.bookaf.domain.shared.Ticker;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Propiedades del casado sobre secuencias aleatorias de órdenes (todos los tipos y TIF, ambos lados,
 * precios cerca del medio y algunos lejos para provocar halts) y cancelaciones.
 */
class OrderBookProperties {

    private static final Ticker T = Ticker.of("BKAF");
    private static final AccountId HOUSE = AccountId.of("HOUSE");
    private static final List<AccountId> ACCOUNTS =
            List.of(AccountId.of("A-1"), AccountId.of("A-2"), AccountId.of("A-3"));
    private static final Instant T0 = Instant.parse("2026-11-28T09:00:00Z");

    /** Acción aleatoria: alta (tipo 0..3 = LIMIT GTC, MARKET, IOC, FOK; 4 = MARKET FOK) o cancelación. */
    record Action(boolean cancel, int kind, boolean buy, int ticks, long qty, int account, int cancelIndex, int advanceMs) {
    }

    @Provide
    Arbitrary<List<Action>> actions() {
        Arbitrary<Integer> ticks = Arbitraries.frequencyOf(
                net.jqwik.api.Tuple.of(9, Arbitraries.integers().between(-60, 60)),
                net.jqwik.api.Tuple.of(1, Arbitraries.integers().between(-1500, 1500)));
        Arbitrary<Action> action = Combinators.combine(
                Arbitraries.integers().between(0, 9).map(i -> i == 0),
                Arbitraries.integers().between(0, 4),
                Arbitraries.of(true, false),
                ticks,
                Arbitraries.longs().between(1, 60),
                Arbitraries.integers().between(0, ACCOUNTS.size() - 1),
                Arbitraries.integers().between(0, 1000),
                Arbitraries.frequency(net.jqwik.api.Tuple.of(8, 0), net.jqwik.api.Tuple.of(2, 4000), net.jqwik.api.Tuple.of(1, 16_000))
        ).as(Action::new);
        return action.list().ofMinSize(1).ofMaxSize(80);
    }

    @Property(tries = 1000)
    void elCasadoConservaCantidadesNoCruzaYElLedgerCuadra(@ForAll("actions") List<Action> actions) {
        OrderBook book = OrderBook.opening(T, Price.of("100.00"));
        DoubleEntryLedger ledger = new DoubleEntryLedger(() -> T0);
        List<Order> all = new ArrayList<>();
        Instant now = T0;
        long seq = 0;
        long tradeSeq = 0;

        for (Action a : actions) {
            now = now.plusMillis(a.advanceMs());
            if (a.cancel()) {
                List<Order> open = book.openOrders();
                if (!open.isEmpty()) {
                    Order target = open.get(a.cancelIndex() % open.size());
                    Order cancelled = book.cancel(target.id(), now);
                    assertThat(cancelled.isActive()).isFalse();
                    assertThat(book.find(target.id())).contains(cancelled);
                    assertThat(book.openOrders()).doesNotContain(cancelled);
                }
                assertInvariants(book, all);
                continue;
            }
            seq++;
            Order order = newOrder(a, seq, now, book);
            Side side = order.side();
            BookSnapshot before = book.snapshot(1000, now);
            MatchResult result;
            try {
                long base = tradeSeq;
                final long[] counter = {base};
                result = book.submit(order, now, () -> ++counter[0]);
                tradeSeq = counter[0];
            } catch (MarketHaltedException halted) {
                assertThat(order.status()).isEqualTo(dev.pedrogomez.bookaf.domain.order.OrderStatus.NEW);
                assertThat(book.snapshot(1000, now)).isEqualTo(before);
                continue;
            }
            all.add(order);

            long traded = 0;
            for (Trade t : result.trades()) {
                traded += t.quantity().units();
                ledger.post(TradeSettlement.entryFor(t, TradeSettlement.DEFAULT_FEE_RATE, HOUSE));
                assertThat(t.aggressor()).isEqualTo(side);
                assertThat(order.acceptsPrice(t.price())).as("precio dentro del límite de la agresora").isTrue();
                OrderId makerId = side == Side.BUY ? t.sellOrderId() : t.buyOrderId();
                Order maker = result.touchedMakers().stream().filter(m -> m.id().equals(makerId)).findFirst().orElseThrow();
                assertThat(maker.limitPrice()).as("precio de ejecución = maker").contains(t.price());
            }
            assertThat(order.filled().units()).as("Σ trades = ejecutado de la agresora").isEqualTo(traded);
            if (order.tif() == TimeInForce.FOK) {
                assertThat(order.filled().isZero() || order.remaining().isZero()).as("FOK todo o nada").isTrue();
            }
            if (order.tif() != TimeInForce.GTC || result.haltTriggered()) {
                assertThat(order.isActive()).as("IOC/FOK/MARKET o halt nunca quedan vivas").isFalse();
            }
            assertInvariants(book, all);
        }

        IntegrityReport report = ledger.verify();
        assertThat(report.ok()).isTrue();
        assertThat(report.totalDebits()).isEqualTo(report.totalCredits());
    }

    private static Order newOrder(Action a, long seq, Instant now, OrderBook book) {
        BigDecimal mid = book.mid().or(book::lastPrice).orElse(Price.of("100.00")).value();
        Price price = Price.ofRounded(mid.add(BigDecimal.valueOf(a.ticks(), 2)), java.math.RoundingMode.UNNECESSARY);
        Side side = a.buy() ? Side.BUY : Side.SELL;
        OrderId id = OrderId.next(seq);
        AccountId account = ACCOUNTS.get(a.account());
        Quantity qty = Quantity.of(a.qty());
        return switch (a.kind()) {
            case 0 -> Order.limit(id, account, T, side, price, qty, TimeInForce.GTC, seq, now);
            case 1 -> Order.market(id, account, T, side, qty, seq, now);
            case 2 -> Order.limit(id, account, T, side, price, qty, TimeInForce.IOC, seq, now);
            case 3 -> Order.limit(id, account, T, side, price, qty, TimeInForce.FOK, seq, now);
            default -> Order.market(id, account, T, side, qty, TimeInForce.FOK, seq, now);
        };
    }

    private static void assertInvariants(OrderBook book, List<Order> all) {
        for (Order o : all) {
            assertThat(o.filled().plus(o.remaining())).as("filled + remaining == original en %s", o).isEqualTo(o.original());
        }
        if (book.bestBid().isPresent() && book.bestAsk().isPresent()) {
            assertThat(book.bestBid().get()).as("libro cruzado").isLessThan(book.bestAsk().get());
        }
        for (Order o : book.openOrders()) {
            assertThat(o.isActive()).isTrue();
            assertThat(o.type()).isEqualTo(OrderType.LIMIT);
            assertThat(o.tif()).isEqualTo(TimeInForce.GTC);
        }
    }
}
