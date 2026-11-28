package dev.pedrogomez.bookaf.domain;

import dev.pedrogomez.bookaf.domain.account.Account;
import dev.pedrogomez.bookaf.domain.account.RiskProfile;
import dev.pedrogomez.bookaf.domain.order.Order;
import dev.pedrogomez.bookaf.domain.order.Side;
import dev.pedrogomez.bookaf.domain.order.TimeInForce;
import dev.pedrogomez.bookaf.domain.shared.AccountId;
import dev.pedrogomez.bookaf.domain.shared.Money;
import dev.pedrogomez.bookaf.domain.shared.OrderId;
import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Quantity;
import dev.pedrogomez.bookaf.domain.shared.Ticker;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Fábrica de órdenes y cuentas para los tests de dominio. Cada instancia lleva su propio contador de secuencia. */
public final class Fixtures {

    public static final Instant T0 = Instant.parse("2026-11-28T09:00:00Z");
    public static final Ticker BKAF = Ticker.of("BKAF");
    public static final AccountId ALICE = AccountId.of("ALICE");
    public static final AccountId BOB = AccountId.of("BOB");
    public static final AccountId CAROL = AccountId.of("CAROL");
    public static final AccountId HOUSE = AccountId.of("HOUSE");
    public static final BigDecimal FEE_RATE = new BigDecimal("0.0005");
    public static final BigDecimal COLLAR = new BigDecimal("0.10");

    private long seq;

    public long nextSeq() {
        return ++seq;
    }

    public Order limit(AccountId account, Side side, String price, long qty, TimeInForce tif) {
        long s = nextSeq();
        return Order.limit(OrderId.next(s), account, BKAF, side, px(price), q(qty), tif, s, T0);
    }

    /** BUY LIMIT GTC de ALICE. */
    public Order buy(String price, long qty) {
        return limit(ALICE, Side.BUY, price, qty, TimeInForce.GTC);
    }

    /** SELL LIMIT GTC de BOB. */
    public Order sell(String price, long qty) {
        return limit(BOB, Side.SELL, price, qty, TimeInForce.GTC);
    }

    public Order market(AccountId account, Side side, long qty) {
        long s = nextSeq();
        return Order.market(OrderId.next(s), account, BKAF, side, q(qty), s, T0);
    }

    public Order market(AccountId account, Side side, long qty, TimeInForce tif) {
        long s = nextSeq();
        return Order.market(OrderId.next(s), account, BKAF, side, q(qty), tif, s, T0);
    }

    public static Price px(String value) {
        return Price.of(value);
    }

    public static Quantity q(long units) {
        return Quantity.of(units);
    }

    public static Money eur(String amount) {
        return Money.of(amount);
    }

    public static RiskProfile demoRisk() {
        return new RiskProfile(eur("250000.00"), Optional.of(new BigDecimal("0.05")), false);
    }

    public static Account account(AccountId id, String cash, long bkafShares, RiskProfile risk) {
        Map<Ticker, Long> positions = bkafShares == 0 ? Map.of() : Map.of(BKAF, bkafShares);
        return Account.rehydrate(id, id.value(), risk, eur(cash), positions, List.of());
    }
}
