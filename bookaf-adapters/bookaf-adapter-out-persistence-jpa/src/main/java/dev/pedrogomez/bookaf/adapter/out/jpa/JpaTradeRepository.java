package dev.pedrogomez.bookaf.adapter.out.jpa;

import dev.pedrogomez.bookaf.adapter.out.jpa.repository.TradeJpaRepository;
import dev.pedrogomez.bookaf.application.port.out.TradeRepository;
import dev.pedrogomez.bookaf.domain.book.Trade;
import dev.pedrogomez.bookaf.domain.shared.Ticker;
import jakarta.persistence.EntityManager;
import org.springframework.data.domain.Limit;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.List;
import java.util.Objects;

/** Trades en {@code trades}. */
public final class JpaTradeRepository implements TradeRepository {

    private final JpaSupport jpa;
    private final TradeJpaRepository rows;

    public JpaTradeRepository(EntityManager em, PlatformTransactionManager transactionManager,
                              TradeJpaRepository rows) {
        this.jpa = new JpaSupport(em, transactionManager);
        this.rows = Objects.requireNonNull(rows, "rows");
    }

    @Override
    public void saveAll(List<Trade> trades) {
        Objects.requireNonNull(trades, "trades");
        if (trades.isEmpty()) {
            return;
        }
        jpa.inTx(() -> trades.forEach(trade -> jpa.em().persist(TradeMapper.toEntity(trade))));
    }

    @Override
    public List<Trade> recent(Ticker ticker, int limit) {
        Objects.requireNonNull(ticker, "ticker");
        if (limit < 0) {
            throw new IllegalArgumentException("limit < 0");
        }
        if (limit == 0) {
            return List.of();
        }
        return jpa.inTx(() -> rows.findByTickerOrderBySequenceDesc(ticker.symbol(), Limit.of(limit)).stream()
                .map(TradeMapper::toDomain).toList());
    }

    @Override
    public void reset() {
        jpa.truncate("trades");
    }
}
