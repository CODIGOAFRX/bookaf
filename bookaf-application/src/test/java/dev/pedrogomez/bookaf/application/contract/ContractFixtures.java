package dev.pedrogomez.bookaf.application.contract;

import dev.pedrogomez.bookaf.application.port.in.OrderView;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderResult;
import dev.pedrogomez.bookaf.application.port.in.TradeView;
import dev.pedrogomez.bookaf.domain.account.Account;
import dev.pedrogomez.bookaf.domain.account.Reservation;
import dev.pedrogomez.bookaf.domain.account.RiskProfile;
import dev.pedrogomez.bookaf.domain.book.Trade;
import dev.pedrogomez.bookaf.domain.ledger.EntryDraft;
import dev.pedrogomez.bookaf.domain.ledger.SeedDeposits;
import dev.pedrogomez.bookaf.domain.ledger.TradeSettlement;
import dev.pedrogomez.bookaf.domain.order.Order;
import dev.pedrogomez.bookaf.domain.order.Side;
import dev.pedrogomez.bookaf.domain.order.TimeInForce;
import dev.pedrogomez.bookaf.domain.shared.AccountId;
import dev.pedrogomez.bookaf.domain.shared.Money;
import dev.pedrogomez.bookaf.domain.shared.OrderId;
import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Quantity;
import dev.pedrogomez.bookaf.domain.shared.Ticker;
import dev.pedrogomez.bookaf.domain.shared.TradeId;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Datos de prueba comunes a las suites de contrato. Los instantes van en milisegundos exactos
 * para que sobrevivan a una columna {@code timestamptz}.
 */
public final class ContractFixtures {

    public static final Ticker BKAF = Ticker.of("BKAF");
    public static final Ticker NOVA = Ticker.of("NOVA");
    public static final Ticker ORBX = Ticker.of("ORBX");
    public static final AccountId ALICE = AccountId.of("ALICE");
    public static final AccountId BOB = AccountId.of("BOB");
    public static final AccountId HOUSE = AccountId.of("HOUSE");
    public static final AccountId SYSTEM = AccountId.of("SYSTEM");
    public static final Instant T0 = Instant.parse("2026-11-28T09:00:00.123Z");

    private ContractFixtures() {
    }

    /** NOVA, BKAF y ORBX (desordenados a propósito). */
    public static Map<Ticker, Price> openingPrices() {
        Map<Ticker, Price> prices = new LinkedHashMap<>();
        prices.put(NOVA, Price.of("42.50"));
        prices.put(BKAF, Price.of("100.00"));
        prices.put(ORBX, Price.of("250.00"));
        return prices;
    }

    public static Order limit(long seq, AccountId account, Ticker ticker, Side side, String price, long qty) {
        return Order.limit(OrderId.next(seq), account, ticker, side, Price.of(price), Quantity.of(qty), TimeInForce.GTC,
                seq, T0.plusMillis(seq));
    }

    public static Account account(AccountId id, String cash) {
        Account account = Account.rehydrate(id, "Cuenta " + id,
                new RiskProfile(Money.of("250000.00"), Optional.of(new BigDecimal("0.05")), false),
                Money.of(cash), Map.of(BKAF, 500L, NOVA, 20L), List.of());
        return account;
    }

    public static Reservation buyReservation(long orderSeq, String cash, String exposure) {
        return new Reservation(OrderId.next(orderSeq), Money.of(cash), BKAF, 0, Money.of(exposure));
    }

    public static Reservation sellReservation(long orderSeq, long shares, String exposure) {
        return new Reservation(OrderId.next(orderSeq), Money.ZERO, BKAF, shares, Money.of(exposure));
    }

    public static Trade trade(long seq, Ticker ticker, String price, long qty) {
        return new Trade(TradeId.next(seq), ticker, Price.of(price), Quantity.of(qty), OrderId.next(seq * 10),
                OrderId.next(seq * 10 + 1), ALICE, BOB, Side.BUY, T0.plusMillis(seq), seq);
    }

    public static EntryDraft deposit(AccountId owner, String cash) {
        return SeedDeposits.depositFor(owner, Money.of(cash), Map.of(BKAF, 10L), SYSTEM).orElseThrow();
    }

    public static EntryDraft tradeEntry(long seq) {
        return TradeSettlement.entryFor(trade(seq, BKAF, "100.25", 4), TradeSettlement.DEFAULT_FEE_RATE, HOUSE);
    }

    public static SubmitOrderResult submitResult(long seq) {
        Order order = limit(seq, ALICE, BKAF, Side.BUY, "100.25", 10);
        order.fill(Quantity.of(4));
        return new SubmitOrderResult(OrderView.from(order), List.of(TradeView.from(trade(seq, BKAF, "100.25", 4))),
                false, false);
    }
}
