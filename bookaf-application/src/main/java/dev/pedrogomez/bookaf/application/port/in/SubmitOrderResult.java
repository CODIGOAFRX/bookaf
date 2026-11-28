package dev.pedrogomez.bookaf.application.port.in;

import java.util.List;
import java.util.Objects;

/**
 * Resultado de un alta de orden.
 *
 * @param replayed {@code true} si se devuelve el resultado guardado de una petición idempotente anterior
 */
public record SubmitOrderResult(OrderView order, List<TradeView> trades, boolean replayed, boolean haltTriggered) {

    public SubmitOrderResult {
        Objects.requireNonNull(order, "order");
        trades = List.copyOf(trades);
    }

    public SubmitOrderResult asReplayed() {
        return new SubmitOrderResult(order, trades, true, haltTriggered);
    }
}
