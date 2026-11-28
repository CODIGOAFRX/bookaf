package dev.pedrogomez.bookaf.domain.book;

import dev.pedrogomez.bookaf.domain.order.Order;

import java.util.List;
import java.util.Objects;

/**
 * Resultado de {@link OrderBook#submit}. {@code incoming}, {@code touchedMakers} y {@code selfTradeCancelled} son
 * las propias entidades del libro (sin copiar), ya con su estado final; cada maker aparece una sola vez.
 *
 * @param touchedMakers      órdenes en reposo que han casado con la agresora
 * @param selfTradeCancelled órdenes en reposo de la misma cuenta que la agresora, canceladas con
 *                           {@code SELF_TRADE_PREVENTION}: la aplicación libera sus reservas y publica su cancelación
 */
public record MatchResult(Order incoming, List<Trade> trades, List<Order> touchedMakers, boolean haltTriggered,
                          List<Order> selfTradeCancelled) {

    public MatchResult {
        Objects.requireNonNull(incoming, "incoming");
        trades = List.copyOf(trades);
        touchedMakers = List.copyOf(touchedMakers);
        selfTradeCancelled = List.copyOf(selfTradeCancelled);
    }

    /** Sin cancelaciones por auto-cruce. */
    public MatchResult(Order incoming, List<Trade> trades, List<Order> touchedMakers, boolean haltTriggered) {
        this(incoming, trades, touchedMakers, haltTriggered, List.of());
    }
}
