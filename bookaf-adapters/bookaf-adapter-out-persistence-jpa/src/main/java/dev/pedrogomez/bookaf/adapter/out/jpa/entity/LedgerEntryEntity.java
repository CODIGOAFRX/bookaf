package dev.pedrogomez.bookaf.adapter.out.jpa.entity;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.Immutable;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Fila de {@code ledger_entries} con sus apuntes en {@code ledger_postings} (en orden, porque el hash depende de él).
 * Es {@link Immutable}: Hibernate nunca emite UPDATE, y si alguien lo intentara el trigger de la base lo impediría.
 */
@Entity
@Immutable
@Table(name = "ledger_entries")
public class LedgerEntryEntity {

    @Id
    @Column(name = "sequence")
    private long sequence;

    @Column(name = "entry_id", nullable = false, length = 64)
    private String entryId;

    @Column(name = "posted_at", nullable = false)
    private Instant postedAt;

    @Column(name = "kind", nullable = false, length = 16)
    private String kind;

    @Column(name = "description", nullable = false)
    private String description;

    @Column(name = "trade_id", length = 64)
    private String tradeId;

    @Column(name = "previous_hash", nullable = false, length = 64)
    private String previousHash;

    @Column(name = "hash", nullable = false, length = 64)
    private String hash;

    @ElementCollection
    @BatchSize(size = 256)
    @CollectionTable(name = "ledger_postings", joinColumns = @JoinColumn(name = "entry_sequence"))
    @OrderColumn(name = "position")
    private List<PostingEmbeddable> postings = new ArrayList<>();

    protected LedgerEntryEntity() {
    }

    public LedgerEntryEntity(long sequence, String entryId, Instant postedAt, String kind, String description,
                             String tradeId, String previousHash, String hash, List<PostingEmbeddable> postings) {
        this.sequence = sequence;
        this.entryId = entryId;
        this.postedAt = postedAt;
        this.kind = kind;
        this.description = description;
        this.tradeId = tradeId;
        this.previousHash = previousHash;
        this.hash = hash;
        this.postings = new ArrayList<>(postings);
    }

    public long getSequence() { return sequence; }
    public String getEntryId() { return entryId; }
    public Instant getPostedAt() { return postedAt; }
    public String getKind() { return kind; }
    public String getDescription() { return description; }
    public String getTradeId() { return tradeId; }
    public String getPreviousHash() { return previousHash; }
    public String getHash() { return hash; }
    public List<PostingEmbeddable> getPostings() { return postings; }
}
