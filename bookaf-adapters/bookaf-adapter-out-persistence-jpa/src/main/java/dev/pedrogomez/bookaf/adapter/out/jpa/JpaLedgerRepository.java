package dev.pedrogomez.bookaf.adapter.out.jpa;

import dev.pedrogomez.bookaf.adapter.out.jpa.entity.LedgerEntryEntity;
import dev.pedrogomez.bookaf.adapter.out.jpa.repository.LedgerEntryJpaRepository;
import dev.pedrogomez.bookaf.application.port.out.ClockPort;
import dev.pedrogomez.bookaf.application.port.out.LedgerRepository;
import dev.pedrogomez.bookaf.domain.ledger.DoubleEntryLedger;
import dev.pedrogomez.bookaf.domain.ledger.EntryDraft;
import dev.pedrogomez.bookaf.domain.ledger.IntegrityReport;
import dev.pedrogomez.bookaf.domain.ledger.JournalEntry;
import jakarta.persistence.EntityManager;
import org.springframework.data.domain.Limit;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Libro diario en {@code ledger_entries} + {@code ledger_postings}. Solo inserta: un trigger de la base rechaza
 * cualquier UPDATE o DELETE. Cada asiento se encadena con el hash del último guardado, que se lee dentro de la misma
 * transacción (el sequencer de la aplicación garantiza un único escritor; la PK de {@code sequence} lo respalda).
 */
public final class JpaLedgerRepository implements LedgerRepository {

    private final JpaSupport jpa;
    private final LedgerEntryJpaRepository rows;
    private final ClockPort clock;

    public JpaLedgerRepository(EntityManager em, PlatformTransactionManager transactionManager,
                               LedgerEntryJpaRepository rows, ClockPort clock) {
        this.jpa = new JpaSupport(em, transactionManager);
        this.rows = Objects.requireNonNull(rows, "rows");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public JournalEntry append(EntryDraft draft) {
        Objects.requireNonNull(draft, "draft");
        return jpa.inTx(() -> {
            // La consulta vacía antes el contexto (flush automático), así ve los asientos de esta misma transacción.
            Optional<LedgerEntryEntity> last = rows.findFirstByOrderBySequenceDesc();
            long sequence = last.map(e -> e.getSequence() + 1).orElse(1L);
            String previousHash = last.map(LedgerEntryEntity::getHash).orElse(JournalEntry.GENESIS_HASH);
            JournalEntry entry = JournalEntry.seal(sequence, clock.now(), draft, previousHash);
            jpa.em().persist(LedgerMapper.toEntity(entry));
            return entry;
        });
    }

    @Override
    public List<JournalEntry> recent(int limit) {
        if (limit < 0) {
            throw new IllegalArgumentException("limit < 0");
        }
        if (limit == 0) {
            return List.of();
        }
        return jpa.inTx(() -> rows.findAllByOrderBySequenceDesc(Limit.of(limit)).stream()
                .map(LedgerMapper::toDomain).toList());
    }

    @Override
    public IntegrityReport verify() {
        List<JournalEntry> entries = jpa.inTx(() -> rows.findAllWithPostings().stream()
                .map(LedgerMapper::toDomain).toList());
        return DoubleEntryLedger.verify(entries);
    }

    @Override
    public void reset() {
        jpa.truncate("ledger_postings", "ledger_entries");
    }
}
