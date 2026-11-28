package dev.pedrogomez.bookaf.adapter.out.jpa.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

import java.math.BigDecimal;
import java.time.Instant;

/** Fila de {@code trades}. Un trade nunca cambia. */
@Entity
@Immutable
@Table(name = "trades")
public class TradeEntity {

    @Id
    @Column(name = "id", length = 64)
    private String id;

    @Column(name = "sequence", nullable = false)
    private long sequence;

    @Column(name = "ticker", nullable = false, length = 6)
    private String ticker;

    @Column(name = "price", nullable = false, precision = 19, scale = 2)
    private BigDecimal price;

    @Column(name = "quantity", nullable = false)
    private long quantity;

    @Column(name = "buy_order_id", nullable = false, length = 64)
    private String buyOrderId;

    @Column(name = "sell_order_id", nullable = false, length = 64)
    private String sellOrderId;

    @Column(name = "buy_account_id", nullable = false, length = 32)
    private String buyAccountId;

    @Column(name = "sell_account_id", nullable = false, length = 32)
    private String sellAccountId;

    @Column(name = "aggressor", nullable = false, length = 4)
    private String aggressor;

    @Column(name = "executed_at", nullable = false)
    private Instant executedAt;

    protected TradeEntity() {
    }

    public TradeEntity(String id, long sequence, String ticker, BigDecimal price, long quantity, String buyOrderId,
                       String sellOrderId, String buyAccountId, String sellAccountId, String aggressor,
                       Instant executedAt) {
        this.id = id;
        this.sequence = sequence;
        this.ticker = ticker;
        this.price = price;
        this.quantity = quantity;
        this.buyOrderId = buyOrderId;
        this.sellOrderId = sellOrderId;
        this.buyAccountId = buyAccountId;
        this.sellAccountId = sellAccountId;
        this.aggressor = aggressor;
        this.executedAt = executedAt;
    }

    public String getId() { return id; }
    public long getSequence() { return sequence; }
    public String getTicker() { return ticker; }
    public BigDecimal getPrice() { return price; }
    public long getQuantity() { return quantity; }
    public String getBuyOrderId() { return buyOrderId; }
    public String getSellOrderId() { return sellOrderId; }
    public String getBuyAccountId() { return buyAccountId; }
    public String getSellAccountId() { return sellAccountId; }
    public String getAggressor() { return aggressor; }
    public Instant getExecutedAt() { return executedAt; }
}
