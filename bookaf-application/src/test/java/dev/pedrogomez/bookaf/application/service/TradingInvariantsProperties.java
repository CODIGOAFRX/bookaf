package dev.pedrogomez.bookaf.application.service;

import dev.pedrogomez.bookaf.application.fakes.FakeWorld;
import dev.pedrogomez.bookaf.application.port.in.OrderRejectedException;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderCommand;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderResult;
import dev.pedrogomez.bookaf.application.port.in.TradeView;
import dev.pedrogomez.bookaf.domain.account.Account;
import dev.pedrogomez.bookaf.domain.account.Reservation;
import dev.pedrogomez.bookaf.domain.book.MarketHaltedException;
import dev.pedrogomez.bookaf.domain.book.OrderBook;
import dev.pedrogomez.bookaf.domain.ledger.DoubleEntryLedger;
import dev.pedrogomez.bookaf.domain.ledger.IntegrityReport;
import dev.pedrogomez.bookaf.domain.ledger.LedgerAccount;
import dev.pedrogomez.bookaf.domain.ledger.TradeSettlement;
import dev.pedrogomez.bookaf.domain.order.Order;
import dev.pedrogomez.bookaf.domain.order.OrderType;
import dev.pedrogomez.bookaf.domain.order.Side;
import dev.pedrogomez.bookaf.domain.order.TimeInForce;
import dev.pedrogomez.bookaf.domain.risk.PreTradeRiskPolicy;
import dev.pedrogomez.bookaf.domain.shared.AccountId;
import dev.pedrogomez.bookaf.domain.shared.Money;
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
import net.jqwik.api.Tuple;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Invariantes de extremo a extremo con los servicios reales y los dobles en memoria ({@link FakeWorld}):
 * ledger cuadrado e Ã­ntegro, proyecciÃ³n de cuentas = ledger, reservas coherentes, efectivo disponible de las
 * cuentas DEMO nunca negativo y la reserva de una BUY cubre siempre su gasto como agresora.
 */
class TradingInvariantsProperties {

    private static final List<AccountId> TRADERS = List.of(DemoSeed.USER, DemoSeed.DEMO_2, DemoSeed.DEMO_3,
            DemoSeed.MM_1, DemoSeed.MM_2);
    private static final Set<AccountId> DEMO = Set.of(DemoSeed.USER, DemoSeed.DEMO_2, DemoSeed.DEMO_3);
    private static final List<Ticker> TICKERS = List.of(DemoSeed.BKAF, DemoSeed.NOVA);
    private static final PreTradeRiskPolicy RISK = new PreTradeRiskPolicy();

    /** kind: 0 LIMIT GTC, 1 MARKET IOC, 2 LIMIT IOC, 3 LIMIT FOK, 4 MARKET FOK. bp: desviaciÃ³n del precio en puntos bÃ¡sicos. */
    record Action(boolean cancel, int account, int ticker, int kind, boolean buy, int bp, long qty, int pick, int advanceMs) {
    }

    @Provide
    Arbitrary<List<Action>> actions() {
        Arbitrary<Action> action = Combinators.combine(
                Arbitraries.integers().between(0, 7).map(i -> i == 0),
                Arbitraries.integers().between(0, TRADERS.size() - 1),
                Arbitraries.integers().between(0, TICKERS.size() - 1),
                Arbitraries.integers().between(0, 4),
                Arbitraries.of(true, false),
                Arbitraries.integers().between(-120, 120),
                Arbitraries.frequencyOf(Tuple.of(7, Arbitraries.longs().between(1, 40)),
                        Tuple.of(3, Arbitraries.longs().between(41, 400))),
                Arbitraries.integers().between(0, 999)
        ).as((cancel, account, ticker, kind, buy, bp, qty, pick) ->
                new Action(cancel, account, ticker, kind, buy, bp, qty, pick, 0));
        Arbitrary<Integer> advance = Arbitraries.frequency(Tuple.of(8, 0), Tuple.of(3, 2_000), Tuple.of(1, 16_000));
        return Combinators.combine(action, advance)
                .as((a, ms) -> new Action(a.cancel(), a.account(), a.ticker(), a.kind(), a.buy(), a.bp(), a.qty(), a.pick(), ms))
                .list().ofMinSize(1).ofMaxSize(40);
    }

    @Property(tries = 400)
    void ledgerProyeccionYReservasSeMantienen(@ForAll("actions") List<Action> actions) {
        run(actions, false);
    }

    @Property(tries = 1500)
    void laReservaDeUnaBuyCubreSuGastoComoAgresora(@ForAll("actions") List<Action> actions) {
        run(actions, true);
    }

    private static void run(List<Action> actions, boolean checkCoverage) {
        FakeWorld world = FakeWorld.seeded();
        assertInvariants(world);
        for (Action a : actions) {
            world.clock.advance(Duration.ofMillis(a.advanceMs()));
            Ticker ticker = TICKERS.get(a.ticker());
            if (a.cancel()) {
                List<Order> open = world.books.load(ticker).openOrders();
                if (!open.isEmpty()) {
                    Order target = open.get(a.pick() % open.size());
                    world.orders.cancel(target.accountId(), target.id());
                }
            } else {
                submit(world, a, ticker, checkCoverage);
            }
            if (!checkCoverage) {
                assertInvariants(world);
            }
        }
    }

    private static void submit(FakeWorld world, Action a, Ticker ticker, boolean checkCoverage) {
        AccountId accountId = TRADERS.get(a.account());
        OrderBook book = world.books.load(ticker);
        Optional<Price> reference = book.lastPrice().or(book::mid);
        Price anchor = reference.orElseThrow();
        Price price = Price.ofRounded(anchor.value().multiply(BigDecimal.ONE.add(BigDecimal.valueOf(a.bp(), 4))),
                RoundingMode.HALF_EVEN);
        Side side = a.buy() ? Side.BUY : Side.SELL;
        Quantity qty = Quantity.of(a.qty());
        SubmitOrderCommand command = switch (a.kind()) {
            case 0 -> SubmitOrderCommand.limit(accountId, ticker, side, qty, price, TimeInForce.GTC);
            case 1 -> SubmitOrderCommand.market(accountId, ticker, side, qty);
            case 2 -> SubmitOrderCommand.limit(accountId, ticker, side, qty, price, TimeInForce.IOC);
            case 3 -> SubmitOrderCommand.limit(accountId, ticker, side, qty, price, TimeInForce.FOK);
            default -> new SubmitOrderCommand(Optional.empty(), accountId, ticker, side, OrderType.MARKET,
                    TimeInForce.FOK, qty, Optional.empty());
        };

        // Reserva que aprobarÃ¡ el riesgo (misma referencia que OrderService: lastPrice o, si no hay, el medio).
        Order shadow = command.type() == OrderType.LIMIT
                ? Order.limit(OrderId.of("SHADOW"), accountId, ticker, side, price, qty, command.tif(), 0, world.clock.now())
                : Order.market(OrderId.of("SHADOW"), accountId, ticker, side, qty, command.tif(), 0, world.clock.now());
        Reservation expected = RISK.reservationFor(shadow, qty, reference, TradingConfig.DEFAULT.feeRate(),
                TradingConfig.DEFAULT.marketCollar());

        SubmitOrderResult result;
        try {
            result = world.orders.submit(command);
        } catch (OrderRejectedException | MarketHaltedException expectedRejection) {
            return;
        }
        assertThat(result.order().filled().plus(result.order().remaining())).isEqualTo(result.order().original());

        if (checkCoverage && side == Side.BUY) {
            Money spent = Money.ZERO;
            for (TradeView t : result.trades()) {
                Money notional = t.price().times(t.quantity());
                spent = spent.plus(notional).plus(TradeSettlement.feeFor(notional, TradingConfig.DEFAULT.feeRate()));
            }
            Money stillReserved = world.accounts.find(accountId).orElseThrow().reservation(result.order().id())
                    .map(Reservation::cash).orElse(Money.ZERO);
            assertThat(spent.plus(stillReserved))
                    .as("gasto como agresora (%s) + reserva viva (%s) <= reserva aprobada (%s) Â· %s, ref %s, trades %s",
                            spent, stillReserved, expected.cash(), command, reference, result.trades())
                    .isLessThanOrEqualTo(expected.cash());
        }
    }

    private static void assertInvariants(FakeWorld world) {
        IntegrityReport report = world.queries.integrity();
        assertThat(report.ok()).as("ledger Ã­ntegro y cuadrado").isTrue();
        assertThat(report.totalDebits()).as("Î£ DEBIT = Î£ CREDIT por activo").isEqualTo(report.totalCredits());

        DoubleEntryLedger ledger = DoubleEntryLedger.of(world.ledger.entries(), world.clock::now);
        Set<OrderId> active = new HashSet<>();
        for (Ticker ticker : world.books.tickers()) {
            OrderBook book = world.books.load(ticker);
            for (Order o : book.openOrders()) {
                active.add(o.id());
                assertThat(world.accounts.find(o.accountId()).orElseThrow().reservation(o.id()))
                        .as("toda orden en reposo tiene reserva: %s", o).isPresent();
            }
            for (Order o : book.closedOrders()) {
                assertThat(o.filled().plus(o.remaining())).as("conservaciÃ³n en %s", o).isEqualTo(o.original());
            }
            if (book.bestBid().isPresent() && book.bestAsk().isPresent()) {
                assertThat(book.bestBid().get()).as("libro %s cruzado", ticker).isLessThan(book.bestAsk().get());
            }
        }

        for (Account account : world.accounts.all()) {
            BigDecimal ledgerCash = ledger.balanceOf(LedgerAccount.cash(account.id()))
                    .add(ledger.balanceOf(LedgerAccount.fees(account.id())));
            assertThat(account.cash().amount()).as("efectivo de %s = ledger", account.id()).isEqualByComparingTo(ledgerCash);
            for (Ticker ticker : world.books.tickers()) {
                assertThat(BigDecimal.valueOf(account.position(ticker)))
                        .as("posiciÃ³n %s de %s = ledger", ticker, account.id())
                        .isEqualByComparingTo(ledger.balanceOf(LedgerAccount.securities(account.id(), ticker)));
            }
            for (OrderId reserved : account.reservations().keySet()) {
                assertThat(active).as("reserva huÃ©rfana %s en %s", reserved, account.id()).contains(reserved);
            }
            if (DEMO.contains(account.id())) {
                assertThat(account.availableCash()).as("efectivo disponible de %s", account.id())
                        .isGreaterThanOrEqualTo(Money.ZERO);
                for (Ticker ticker : world.books.tickers()) {
                    assertThat(account.availableShares(ticker)).as("tÃ­tulos disponibles %s de %s", ticker, account.id())
                            .isGreaterThanOrEqualTo(0);
                }
            }
        }
    }
}
