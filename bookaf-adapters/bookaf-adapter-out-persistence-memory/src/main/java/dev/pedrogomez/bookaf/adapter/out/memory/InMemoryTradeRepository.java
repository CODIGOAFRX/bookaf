package dev.pedrogomez.bookaf.adapter.out.memory;

import dev.pedrogomez.bookaf.application.port.out.TradeRepository;
import dev.pedrogomez.bookaf.domain.book.Trade;
import dev.pedrogomez.bookaf.domain.shared.Ticker;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Trades en memoria, indexados por ticker y ordenados por {@code sequence}. */
public final class InMemoryTradeRepository implements TradeRepository, TxResource<InMemoryTradeRepository.Workspace> {

    static final class Workspace {
        private boolean cleared;
        private final Map<Ticker, List<Trade>> staged = new HashMap<>();
    }

    private final InMemoryTransactionRunner tx;
    private final Map<Ticker, List<Trade>> committed = new HashMap<>();

    public InMemoryTradeRepository(InMemoryTransactionRunner tx) {
        this.tx = Objects.requireNonNull(tx, "tx");
    }

    @Override
    public void saveAll(List<Trade> trades) {
        Objects.requireNonNull(trades, "trades");
        if (trades.isEmpty()) {
            return;
        }
        tx.write(this, ws -> {
            trades.forEach(t -> insertSorted(ws.staged.computeIfAbsent(t.ticker(), k -> new ArrayList<>()), t));
            return null;
        });
    }

    @Override
    public List<Trade> recent(Ticker ticker, int limit) {
        Objects.requireNonNull(ticker, "ticker");
        if (limit < 0) {
            throw new IllegalArgumentException("limit < 0");
        }
        return tx.read(this, ws -> {
            List<Trade> base = ws != null && ws.cleared ? List.of() : committed.getOrDefault(ticker, List.of());
            List<Trade> staged = ws == null ? List.of() : ws.staged.getOrDefault(ticker, List.of());
            // Mezcla de dos listas ordenadas recorriéndolas desde el final.
            List<Trade> result = new ArrayList<>(Math.min(limit, 1024));
            int i = base.size() - 1;
            int j = staged.size() - 1;
            while (result.size() < limit && (i >= 0 || j >= 0)) {
                if (j < 0 || (i >= 0 && base.get(i).sequence() > staged.get(j).sequence())) {
                    result.add(base.get(i--));
                } else {
                    result.add(staged.get(j--));
                }
            }
            return result;
        });
    }

    @Override
    public void reset() {
        tx.write(this, ws -> {
            ws.cleared = true;
            ws.staged.clear();
            return null;
        });
    }

    /** Inserta manteniendo el orden por secuencia (lo normal es añadir al final). */
    private static void insertSorted(List<Trade> list, Trade trade) {
        int index = list.size();
        while (index > 0 && list.get(index - 1).sequence() > trade.sequence()) {
            index--;
        }
        list.add(index, trade);
    }

    @Override
    public Workspace begin() {
        return new Workspace();
    }

    @Override
    public void commit(Workspace ws) {
        if (ws.cleared) {
            committed.clear();
        }
        ws.staged.forEach((ticker, trades) -> {
            List<Trade> target = committed.computeIfAbsent(ticker, k -> new ArrayList<>());
            trades.forEach(trade -> insertSorted(target, trade));
        });
    }
}
