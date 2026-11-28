package dev.pedrogomez.bookaf.application.service;

import dev.pedrogomez.bookaf.application.port.in.HistoricalOrder;
import dev.pedrogomez.bookaf.application.port.in.ReplayMarketUseCase;
import dev.pedrogomez.bookaf.application.port.in.ReplaySummary;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderResult;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderUseCase;
import dev.pedrogomez.bookaf.domain.shared.DomainException;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Reproduce un histórico de órdenes en orden de {@code offsetMillis} y tan rápido como se pueda
 * (el desfase solo ordena; no se espera en tiempo real). Los rechazos no detienen el replay.
 */
public final class ReplayService implements ReplayMarketUseCase {

    private final SubmitOrderUseCase orders;

    public ReplayService(SubmitOrderUseCase orders) {
        this.orders = Objects.requireNonNull(orders, "orders");
    }

    @Override
    public ReplaySummary replay(List<HistoricalOrder> history) {
        Objects.requireNonNull(history, "history");
        List<HistoricalOrder> ordered = history.stream()
                .sorted(Comparator.comparingLong(HistoricalOrder::offsetMillis))
                .toList();
        int accepted = 0;
        int rejected = 0;
        int trades = 0;
        int halts = 0;
        for (HistoricalOrder order : ordered) {
            try {
                SubmitOrderResult result = orders.submit(order.toCommand());
                accepted++;
                trades += result.trades().size();
                if (result.haltTriggered()) {
                    halts++;
                }
            } catch (DomainException | IllegalArgumentException e) {
                rejected++;
            }
        }
        return new ReplaySummary(ordered.size(), accepted, rejected, trades, halts);
    }
}
