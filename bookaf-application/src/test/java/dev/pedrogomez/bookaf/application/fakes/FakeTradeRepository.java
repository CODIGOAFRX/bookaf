package dev.pedrogomez.bookaf.application.fakes;

import dev.pedrogomez.bookaf.application.port.out.TradeRepository;
import dev.pedrogomez.bookaf.domain.book.Trade;
import dev.pedrogomez.bookaf.domain.shared.Ticker;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class FakeTradeRepository implements TradeRepository, TxParticipant {

    private List<Trade> trades = new ArrayList<>();

    @Override
    public void saveAll(List<Trade> newTrades) {
        trades.addAll(newTrades);
    }

    @Override
    public List<Trade> recent(Ticker ticker, int limit) {
        return trades.stream()
                .filter(t -> t.ticker().equals(ticker))
                .sorted(Comparator.comparingLong(Trade::sequence).reversed())
                .limit(limit)
                .toList();
    }

    @Override
    public void reset() {
        trades = new ArrayList<>();
    }

    public List<Trade> all() {
        return List.copyOf(trades);
    }

    @Override
    public Object snapshot() {
        return new ArrayList<>(trades);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void restore(Object snapshot) {
        trades = (List<Trade>) snapshot;
    }
}
