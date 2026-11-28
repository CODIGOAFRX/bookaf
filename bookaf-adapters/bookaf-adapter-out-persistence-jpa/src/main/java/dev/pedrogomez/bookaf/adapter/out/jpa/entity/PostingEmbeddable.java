package dev.pedrogomez.bookaf.adapter.out.jpa.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.math.BigDecimal;

/** Fila de {@code ledger_postings} sin la clave (el asiento y la posición los pone la colección). */
@Embeddable
public class PostingEmbeddable {

    @Column(name = "owner", nullable = false, length = 32)
    private String owner;

    @Column(name = "account_kind", nullable = false, length = 16)
    private String accountKind;

    @Column(name = "asset", nullable = false, length = 8)
    private String asset;

    @Column(name = "direction", nullable = false, length = 6)
    private String direction;

    @Column(name = "amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    protected PostingEmbeddable() {
    }

    public PostingEmbeddable(String owner, String accountKind, String asset, String direction, BigDecimal amount) {
        this.owner = owner;
        this.accountKind = accountKind;
        this.asset = asset;
        this.direction = direction;
        this.amount = amount;
    }

    public String getOwner() { return owner; }
    public String getAccountKind() { return accountKind; }
    public String getAsset() { return asset; }
    public String getDirection() { return direction; }
    public BigDecimal getAmount() { return amount; }
}
