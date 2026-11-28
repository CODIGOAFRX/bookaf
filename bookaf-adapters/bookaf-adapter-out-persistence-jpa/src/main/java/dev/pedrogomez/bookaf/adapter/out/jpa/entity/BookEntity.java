package dev.pedrogomez.bookaf.adapter.out.jpa.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;

/** Fila de {@code books}: un ticker que cotiza, su precio de apertura y el último precio casado. */
@Entity
@Table(name = "books")
public class BookEntity {

    @Id
    @Column(name = "ticker", length = 6)
    private String ticker;

    @Column(name = "opening_price", nullable = false, precision = 19, scale = 2)
    private BigDecimal openingPrice;

    @Column(name = "last_price", nullable = false, precision = 19, scale = 2)
    private BigDecimal lastPrice;

    protected BookEntity() {
    }

    public BookEntity(String ticker, BigDecimal openingPrice, BigDecimal lastPrice) {
        this.ticker = ticker;
        this.openingPrice = openingPrice;
        this.lastPrice = lastPrice;
    }

    public String getTicker() { return ticker; }
    public BigDecimal getOpeningPrice() { return openingPrice; }
    public BigDecimal getLastPrice() { return lastPrice; }
    public void setLastPrice(BigDecimal lastPrice) { this.lastPrice = lastPrice; }
}
