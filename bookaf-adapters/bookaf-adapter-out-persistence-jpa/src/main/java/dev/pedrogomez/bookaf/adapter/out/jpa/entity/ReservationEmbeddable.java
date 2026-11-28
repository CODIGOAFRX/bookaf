package dev.pedrogomez.bookaf.adapter.out.jpa.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.math.BigDecimal;
import java.util.Objects;

/** Fila de {@code reservations} sin la clave (la cuenta y el id de orden los pone la colección). */
@Embeddable
public class ReservationEmbeddable {

    @Column(name = "cash", nullable = false, precision = 19, scale = 2)
    private BigDecimal cash;

    @Column(name = "ticker", nullable = false, length = 6)
    private String ticker;

    @Column(name = "shares", nullable = false)
    private long shares;

    @Column(name = "exposure", nullable = false, precision = 19, scale = 2)
    private BigDecimal exposure;

    protected ReservationEmbeddable() {
    }

    public ReservationEmbeddable(BigDecimal cash, String ticker, long shares, BigDecimal exposure) {
        this.cash = cash;
        this.ticker = ticker;
        this.shares = shares;
        this.exposure = exposure;
    }

    public BigDecimal getCash() { return cash; }
    public String getTicker() { return ticker; }
    public long getShares() { return shares; }
    public BigDecimal getExposure() { return exposure; }

    @Override
    public boolean equals(Object o) {
        return o instanceof ReservationEmbeddable r && cash.compareTo(r.cash) == 0 && ticker.equals(r.ticker)
                && shares == r.shares && exposure.compareTo(r.exposure) == 0;
    }

    @Override
    public int hashCode() {
        return Objects.hash(cash.stripTrailingZeros(), ticker, shares, exposure.stripTrailingZeros());
    }
}
