package dev.pedrogomez.bookaf.domain.ledger;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Supplier;

/** Libro diario de partida doble en memoria, con asientos encadenados por SHA-256. */
public final class DoubleEntryLedger {

    private final Supplier<Instant> clock;
    private final List<JournalEntry> entries = new ArrayList<>();

    public DoubleEntryLedger() {
        this(Instant::now);
    }

    public DoubleEntryLedger(Supplier<Instant> clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** Reconstruye un ledger a partir de asientos ya contabilizados (no los vuelve a sellar). */
    public static DoubleEntryLedger of(List<JournalEntry> existing, Supplier<Instant> clock) {
        DoubleEntryLedger ledger = new DoubleEntryLedger(clock);
        ledger.entries.addAll(existing);
        return ledger;
    }

    /** Contabiliza con la fecha del reloj del ledger. */
    public JournalEntry post(EntryDraft draft) {
        return post(draft, clock.get());
    }

    /** Asigna la siguiente secuencia (desde 1) y encadena el hash con el último asiento. */
    public JournalEntry post(EntryDraft draft, Instant postedAt) {
        Objects.requireNonNull(draft, "draft");
        Objects.requireNonNull(postedAt, "postedAt");
        JournalEntry last = entries.isEmpty() ? null : entries.getLast();
        long sequence = last == null ? 1 : last.sequence() + 1;
        String previousHash = last == null ? JournalEntry.GENESIS_HASH : last.hash();
        JournalEntry entry = JournalEntry.seal(sequence, postedAt, draft, previousHash);
        entries.add(entry);
        return entry;
    }

    /** Los {@code limit} asientos más recientes, del más nuevo al más antiguo. */
    public List<JournalEntry> recent(int limit) {
        if (limit < 0) {
            throw new IllegalArgumentException("limit < 0");
        }
        List<JournalEntry> recent = new ArrayList<>(entries.subList(Math.max(0, entries.size() - limit), entries.size()));
        Collections.reverse(recent);
        return recent;
    }

    public List<JournalEntry> entries() {
        return List.copyOf(entries);
    }

    public int size() {
        return entries.size();
    }

    public IntegrityReport verify() {
        return verify(entries);
    }

    /** Verifica cuadre y cadena de cualquier lista de asientos ordenada por secuencia (la usan los repositorios). */
    public static IntegrityReport verify(List<JournalEntry> entries) {
        Map<String, BigDecimal> debits = new TreeMap<>();
        Map<String, BigDecimal> credits = new TreeMap<>();
        Long firstBroken = null;
        String previousHash = JournalEntry.GENESIS_HASH;
        long expectedSequence = 1;
        boolean allEntriesBalanced = true;
        for (JournalEntry entry : entries) {
            for (Posting p : entry.postings()) {
                Map<String, BigDecimal> target = p.direction() == Direction.DEBIT ? debits : credits;
                target.merge(p.asset(), p.amount(), BigDecimal::add);
            }
            boolean entryBalanced = entry.isBalanced();
            if (!entryBalanced) {
                allEntriesBalanced = false;
            }
            boolean linked = entryBalanced
                    && entry.sequence() == expectedSequence
                    && entry.previousHash().equals(previousHash)
                    && entry.hashMatches();
            if (!linked && firstBroken == null) {
                firstBroken = entry.sequence();
            }
            previousHash = entry.hash();
            expectedSequence = entry.sequence() + 1;
        }
        boolean balanced = allEntriesBalanced && debits.keySet().equals(credits.keySet())
                && debits.entrySet().stream().allMatch(e -> e.getValue().compareTo(credits.get(e.getKey())) == 0);
        return new IntegrityReport(balanced, firstBroken == null, debits, credits, entries.size(),
                Optional.ofNullable(firstBroken));
    }

    /** Saldo de una cuenta contable: Σ DEBIT − Σ CREDIT. */
    public BigDecimal balanceOf(LedgerAccount account) {
        BigDecimal balance = BigDecimal.ZERO;
        for (JournalEntry entry : entries) {
            for (Posting p : entry.postings()) {
                if (p.account().equals(account)) {
                    balance = balance.add(p.signedAmount());
                }
            }
        }
        return balance;
    }

    public Optional<JournalEntry> last() {
        return entries.isEmpty() ? Optional.empty() : Optional.of(entries.getLast());
    }
}
