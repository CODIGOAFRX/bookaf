package dev.pedrogomez.bookaf.domain.ledger;

import dev.pedrogomez.bookaf.domain.shared.EntryId;
import dev.pedrogomez.bookaf.domain.shared.TradeId;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Asiento contabilizado e inmutable, encadenado por hash con el anterior.
 * {@code postedAt} se trunca a microsegundos para que el hash sobreviva a un viaje por PostgreSQL.
 * El constructor valida el cuadre pero no el hash: así se puede cargar una cadena manipulada y detectarla con {@link #hashMatches()}.
 */
public record JournalEntry(EntryId id, long sequence, Instant postedAt, EntryKind kind, String description,
                           Optional<TradeId> tradeId, List<Posting> postings, String previousHash, String hash) {

    /** Hash previo del primer asiento de la cadena. */
    public static final String GENESIS_HASH = "0".repeat(64);

    public JournalEntry {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(postedAt, "postedAt");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(description, "description");
        Objects.requireNonNull(tradeId, "tradeId");
        Objects.requireNonNull(previousHash, "previousHash");
        Objects.requireNonNull(hash, "hash");
        if (sequence < 1) {
            throw new IllegalArgumentException("La secuencia del asiento empieza en 1");
        }
        postedAt = postedAt.truncatedTo(ChronoUnit.MICROS);
        postings = List.copyOf(postings);
        if (!Boolean.TRUE.equals(LOADING.get())) {
            Balancing.requireBalanced(postings);
        }
    }

    /** Marca que el constructor se invoca desde {@link #loaded}: solo vive durante esa llamada y en ese hilo. */
    private static final ThreadLocal<Boolean> LOADING = new ThreadLocal<>();

    /**
     * Rehidrata un asiento leído de persistencia <b>sin validar el cuadre</b>: si alguien manipuló la fila, el asiento
     * se carga igualmente y {@link DoubleEntryLedger#verify} lo informa ({@code balanced=false} y
     * {@code firstBrokenSequence}) en vez de lanzar {@link UnbalancedEntryException}. Para asientos nuevos se usa
     * {@link #seal}, que sí valida.
     */
    public static JournalEntry loaded(EntryId id, long sequence, Instant postedAt, EntryKind kind, String description,
                                      Optional<TradeId> tradeId, List<Posting> postings, String previousHash,
                                      String hash) {
        LOADING.set(Boolean.TRUE);
        try {
            return new JournalEntry(id, sequence, postedAt, kind, description, tradeId, postings, previousHash, hash);
        } finally {
            LOADING.remove();
        }
    }

    /** {@code true} si el asiento tiene al menos dos apuntes y Σ DEBIT = Σ CREDIT por activo. */
    public boolean isBalanced() {
        return Balancing.isBalanced(postings);
    }

    /** Contabiliza un borrador calculando su hash a partir del anterior. */
    public static JournalEntry seal(long sequence, Instant postedAt, EntryDraft draft, String previousHash) {
        Instant at = postedAt.truncatedTo(ChronoUnit.MICROS);
        String hash = computeHash(previousHash, sequence, at, draft.kind(), draft.postings());
        return new JournalEntry(EntryId.next(sequence), sequence, at, draft.kind(), draft.description(),
                draft.tradeId(), draft.postings(), previousHash, hash);
    }

    /** SHA-256 en hex de {@code previousHash|sequence|postedAt|kind|postings canónicos separados por ';'}. */
    public static String computeHash(String previousHash, long sequence, Instant postedAt, EntryKind kind,
                                     List<Posting> postings) {
        String canonicalPostings = postings.stream().map(Posting::canonical).collect(Collectors.joining(";"));
        String material = previousHash + "|" + sequence + "|" + postedAt.truncatedTo(ChronoUnit.MICROS) + "|" + kind
                + "|" + canonicalPostings;
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(material.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible en la JVM", e);
        }
    }

    public String recomputeHash() {
        return computeHash(previousHash, sequence, postedAt, kind, postings);
    }

    public boolean hashMatches() {
        return hash.equals(recomputeHash());
    }
}
