package dev.pedrogomez.bookaf.domain.risk;

import dev.pedrogomez.bookaf.domain.account.Account;
import dev.pedrogomez.bookaf.domain.account.Reservation;
import dev.pedrogomez.bookaf.domain.order.Order;
import dev.pedrogomez.bookaf.domain.order.OrderType;
import dev.pedrogomez.bookaf.domain.order.Side;
import dev.pedrogomez.bookaf.domain.shared.Money;
import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Quantity;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;
import java.util.Optional;

/**
 * Control de riesgo pre-trade. Pura y sin estado. Orden de comprobación:
 * referencia → fat-finger → exposición → poder de compra (BUY) / tenencia (SELL).
 *
 * <p>Nocional: LIMIT = {@code límite × q}; MARKET con precio de protección = {@code protección × q} (la orden no
 * casa más allá, así que la reserva cubre el peor caso); MARKET sin protección = {@code ref × (1 + collar) × q},
 * redondeado hacia arriba. La comisión máxima reservada se redondea hacia arriba (CEILING) y la real de cada trade
 * hacia abajo (FLOOR, ver {@link dev.pedrogomez.bookaf.domain.ledger.TradeSettlement}): Σ floor(fee_i) ≤ ceil(Σ fee_i).
 */
public final class PreTradeRiskPolicy {

    public static final BigDecimal DEFAULT_MARKET_COLLAR = new BigDecimal("0.10");

    public RiskDecision evaluate(Order candidate, Account account, Optional<Price> referencePrice,
                                 BigDecimal feeRate, BigDecimal marketCollar) {
        Objects.requireNonNull(candidate, "candidate");
        Objects.requireNonNull(account, "account");
        Objects.requireNonNull(referencePrice, "referencePrice");
        Objects.requireNonNull(feeRate, "feeRate");
        Objects.requireNonNull(marketCollar, "marketCollar");
        if (!candidate.accountId().equals(account.id())) {
            throw new IllegalArgumentException("La orden " + candidate.id() + " no es de la cuenta " + account.id());
        }

        if (candidate.type() == OrderType.MARKET && referencePrice.isEmpty()) {
            return new RiskDecision.Rejected(RiskRejection.NO_REFERENCE_PRICE,
                    "No hay precio de referencia para valorar una orden a mercado en " + candidate.ticker());
        }

        Optional<BigDecimal> fatFinger = account.risk().fatFingerThreshold();
        if (candidate.type() == OrderType.LIMIT && referencePrice.isPresent() && fatFinger.isPresent()) {
            Price limit = candidate.limitPrice().orElseThrow();
            BigDecimal deviation = limit.deviationFrom(referencePrice.get());
            if (deviation.compareTo(fatFinger.get()) > 0) {
                return new RiskDecision.Rejected(RiskRejection.FAT_FINGER,
                        "El límite " + limit + " se desvía " + percent(deviation) + " de la referencia "
                                + referencePrice.get() + " (máximo " + percent(fatFinger.get()) + ")");
            }
        }

        Reservation reservation = reservationFor(candidate, candidate.remaining(), referencePrice, feeRate, marketCollar);
        Money notional = reservation.exposure();

        Money exposureAfter = account.openExposure().plus(notional);
        if (exposureAfter.compareTo(account.risk().maxExposure()) > 0) {
            return new RiskDecision.Rejected(RiskRejection.EXPOSURE_LIMIT,
                    "La exposición abierta pasaría a " + exposureAfter + " EUR (máximo " + account.risk().maxExposure() + ")");
        }

        if (candidate.side() == Side.BUY) {
            Money available = account.availableCash();
            if (reservation.cash().compareTo(available) > 0) {
                return new RiskDecision.Rejected(RiskRejection.INSUFFICIENT_BUYING_POWER,
                        "Hacen falta " + reservation.cash() + " EUR y hay " + available + " disponibles");
            }
        } else {
            long available = account.availableShares(candidate.ticker());
            if (candidate.remaining().units() > available) {
                return new RiskDecision.Rejected(RiskRejection.INSUFFICIENT_SHARES,
                        "Hacen falta " + candidate.remaining() + " " + candidate.ticker() + " y hay " + available + " disponibles");
            }
        }
        return new RiskDecision.Approved(reservation);
    }

    /**
     * Precio de protección de una MARKET: BUY {@code ref·(1+collar)} redondeado hacia abajo al tick;
     * SELL {@code ref·(1−collar)} redondeado hacia arriba (nunca por debajo de un tick).
     */
    public static Price protectionPrice(Side side, Price reference, BigDecimal marketCollar) {
        if (side == Side.BUY) {
            return Price.ofRounded(reference.value().multiply(BigDecimal.ONE.add(marketCollar)), RoundingMode.FLOOR);
        }
        return Price.ofRounded(reference.value().multiply(BigDecimal.ONE.subtract(marketCollar)), RoundingMode.CEILING);
    }

    /**
     * Reserva para {@code quantity} títulos de la orden (la pendiente, tras una ejecución parcial).
     * BUY reserva nocional + comisión máxima; SELL reserva títulos. Ambas reservan el nocional como exposición.
     *
     * @throws IllegalArgumentException si es MARKET y no hay referencia
     */
    public Reservation reservationFor(Order order, Quantity quantity, Optional<Price> referencePrice,
                                      BigDecimal feeRate, BigDecimal marketCollar) {
        Money notional = notional(order, quantity, referencePrice, marketCollar);
        if (order.side() == Side.BUY) {
            Money cash = notional.plus(maxFee(notional, feeRate));
            return new Reservation(order.id(), cash, order.ticker(), 0, notional);
        }
        return new Reservation(order.id(), Money.ZERO, order.ticker(), quantity.units(), notional);
    }

    public static Money notional(Order order, Quantity quantity, Optional<Price> referencePrice, BigDecimal marketCollar) {
        BigDecimal units = BigDecimal.valueOf(quantity.units());
        if (order.type() == OrderType.LIMIT) {
            return Money.of(order.limitPrice().orElseThrow().value().multiply(units));
        }
        if (order.protectionPrice().isPresent()) {
            return Money.of(order.protectionPrice().get().value().multiply(units));
        }
        Price ref = referencePrice.orElseThrow(() ->
                new IllegalArgumentException("Una orden a mercado necesita precio de referencia"));
        BigDecimal value = ref.value().multiply(BigDecimal.ONE.add(marketCollar)).multiply(units);
        return Money.of(value, RoundingMode.CEILING);
    }

    /** Comisión máxima a reservar: {@code nocional × feeRate} redondeado hacia arriba. */
    public static Money maxFee(Money notional, BigDecimal feeRate) {
        return Money.of(notional.amount().multiply(feeRate), RoundingMode.CEILING);
    }

    private static String percent(BigDecimal fraction) {
        return fraction.movePointRight(2).stripTrailingZeros().toPlainString() + " %";
    }
}
