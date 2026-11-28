package dev.pedrogomez.bookaf.application.port.in;

import java.util.List;

public interface ReplayMarketUseCase {

    /** Envía las órdenes en orden de {@code offsetMillis} (estable), sin esperas reales. */
    ReplaySummary replay(List<HistoricalOrder> orders);
}
