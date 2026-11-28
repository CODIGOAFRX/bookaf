package dev.pedrogomez.bookaf.adapter.out.jpa.entity;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.Table;
import org.hibernate.annotations.BatchSize;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

/** Fila de {@code accounts} con sus posiciones ({@code account_positions}) y reservas ({@code reservations}). */
@Entity
@Table(name = "accounts")
public class AccountEntity {

    @Id
    @Column(name = "id", length = 32)
    private String id;

    @Column(name = "display_name", nullable = false, length = 200)
    private String displayName;

    @Column(name = "cash", nullable = false, precision = 19, scale = 2)
    private BigDecimal cash;

    @Column(name = "max_exposure", nullable = false, precision = 19, scale = 2)
    private BigDecimal maxExposure;

    @Column(name = "fat_finger_threshold", precision = 9, scale = 6)
    private BigDecimal fatFingerThreshold;

    @Column(name = "market_maker", nullable = false)
    private boolean marketMaker;

    @ElementCollection
    @BatchSize(size = 64)
    @CollectionTable(name = "account_positions", joinColumns = @JoinColumn(name = "account_id"))
    @MapKeyColumn(name = "ticker", length = 6)
    @Column(name = "shares", nullable = false)
    private Map<String, Long> positions = new HashMap<>();

    @ElementCollection
    @BatchSize(size = 64)
    @CollectionTable(name = "reservations", joinColumns = @JoinColumn(name = "account_id"))
    @MapKeyColumn(name = "order_id", length = 64)
    private Map<String, ReservationEmbeddable> reservations = new HashMap<>();

    protected AccountEntity() {
    }

    public AccountEntity(String id) {
        this.id = id;
    }

    public void update(String displayName, BigDecimal cash, BigDecimal maxExposure, BigDecimal fatFingerThreshold,
                       boolean marketMaker) {
        this.displayName = displayName;
        this.cash = cash;
        this.maxExposure = maxExposure;
        this.fatFingerThreshold = fatFingerThreshold;
        this.marketMaker = marketMaker;
    }

    public String getId() { return id; }
    public String getDisplayName() { return displayName; }
    public BigDecimal getCash() { return cash; }
    public BigDecimal getMaxExposure() { return maxExposure; }
    public BigDecimal getFatFingerThreshold() { return fatFingerThreshold; }
    public boolean isMarketMaker() { return marketMaker; }

    /** Colección gestionada: se modifica en sitio para que Hibernate calcule el diff. */
    public Map<String, Long> getPositions() { return positions; }

    /** Colección gestionada: se modifica en sitio para que Hibernate calcule el diff. */
    public Map<String, ReservationEmbeddable> getReservations() { return reservations; }
}
