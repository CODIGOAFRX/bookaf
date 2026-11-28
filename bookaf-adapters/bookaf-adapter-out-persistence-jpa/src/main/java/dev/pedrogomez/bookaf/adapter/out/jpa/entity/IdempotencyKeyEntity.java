package dev.pedrogomez.bookaf.adapter.out.jpa.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.ColumnTransformer;

import java.time.Instant;

/** Fila de {@code idempotency_keys}: huella de la petición y resultado serializado en JSON. */
@Entity
@Table(name = "idempotency_keys")
public class IdempotencyKeyEntity {

    @Id
    @Column(name = "idem_key", length = 255)
    private String key;

    @Column(name = "fingerprint", nullable = false, length = 128)
    private String fingerprint;

    /** JSON en texto; la columna es {@code jsonb}, de ahí el cast al escribir. */
    @Column(name = "result", nullable = false, columnDefinition = "jsonb")
    @ColumnTransformer(write = "?::jsonb")
    private String result;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected IdempotencyKeyEntity() {
    }

    public IdempotencyKeyEntity(String key, String fingerprint, String result, Instant createdAt) {
        this.key = key;
        this.fingerprint = fingerprint;
        this.result = result;
        this.createdAt = createdAt;
    }

    public void replace(String fingerprint, String result) {
        this.fingerprint = fingerprint;
        this.result = result;
    }

    public String getKey() { return key; }
    public String getFingerprint() { return fingerprint; }
    public String getResult() { return result; }
    public Instant getCreatedAt() { return createdAt; }
}
