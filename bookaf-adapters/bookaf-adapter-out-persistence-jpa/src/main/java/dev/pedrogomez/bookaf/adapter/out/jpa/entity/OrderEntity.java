package dev.pedrogomez.bookaf.adapter.out.jpa.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

/** Fila de {@code orders}: órdenes activas y terminadas. Los enumerados se guardan por nombre. */
@Entity
@Table(name = "orders")
public class OrderEntity {

    @Id
    @Column(name = "id", length = 64)
    private String id;

    @Column(name = "account_id", nullable = false, length = 32)
    private String accountId;

    @Column(name = "ticker", nullable = false, length = 6)
    private String ticker;

    @Column(name = "side", nullable = false, length = 4)
    private String side;

    @Column(name = "order_type", nullable = false, length = 6)
    private String orderType;

    @Column(name = "tif", nullable = false, length = 3)
    private String tif;

    @Column(name = "limit_price", precision = 19, scale = 2)
    private BigDecimal limitPrice;

    @Column(name = "original_qty", nullable = false)
    private long originalQty;

    @Column(name = "filled_qty", nullable = false)
    private long filledQty;

    @Column(name = "status", nullable = false, length = 16)
    private String status;

    @Column(name = "cancel_reason", length = 32)
    private String cancelReason;

    @Column(name = "sequence", nullable = false)
    private long sequence;

    @Column(name = "accepted_at", nullable = false)
    private Instant acceptedAt;

    protected OrderEntity() {
    }

    public OrderEntity(String id, String accountId, String ticker, String side, String orderType, String tif,
                       BigDecimal limitPrice, long originalQty, long sequence, Instant acceptedAt) {
        this.id = id;
        this.accountId = accountId;
        this.ticker = ticker;
        this.side = side;
        this.orderType = orderType;
        this.tif = tif;
        this.limitPrice = limitPrice;
        this.originalQty = originalQty;
        this.sequence = sequence;
        this.acceptedAt = acceptedAt;
    }

    /** Lo único que cambia de una orden tras darse de alta. */
    public void updateState(long filledQty, String status, String cancelReason) {
        this.filledQty = filledQty;
        this.status = status;
        this.cancelReason = cancelReason;
    }

    public String getId() { return id; }
    public String getAccountId() { return accountId; }
    public String getTicker() { return ticker; }
    public String getSide() { return side; }
    public String getOrderType() { return orderType; }
    public String getTif() { return tif; }
    public BigDecimal getLimitPrice() { return limitPrice; }
    public long getOriginalQty() { return originalQty; }
    public long getFilledQty() { return filledQty; }
    public String getStatus() { return status; }
    public String getCancelReason() { return cancelReason; }
    public long getSequence() { return sequence; }
    public Instant getAcceptedAt() { return acceptedAt; }
}
