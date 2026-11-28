package dev.pedrogomez.bookaf.adapter.out.memory;

import dev.pedrogomez.bookaf.application.port.out.ClockPort;
import dev.pedrogomez.bookaf.application.port.out.LedgerRepository;
import dev.pedrogomez.bookaf.domain.ledger.DoubleEntryLedger;
import dev.pedrogomez.bookaf.domain.ledger.EntryDraft;
import dev.pedrogomez.bookaf.domain.ledger.IntegrityReport;
import dev.pedrogomez.bookaf.domain.ledger.JournalEntry;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Diario append-only en memoria. Los asientos de una transacción se sellan (secuencia + hash encadenado) en su staging
 * y solo se añaden al diario confirmado en el commit. Si otro escritor confirmó asientos entre medias, la cadena ya no
 * enlazaría: el commit se rechaza con {@link IllegalStateException} en vez de romper el diario.
 */
public final class InMemoryLedgerRepository implements LedgerRepository,
        TxResource<InMemoryLedgerRepository.Workspace> {

    /** Staging del diario: {@code cleared} = reset dentro de la transacción. */
    static final class Workspace {
        private boolean cleared;
        private final List<JournalEntry> staged = new ArrayList<>();
        /** Hash del último asiento confirmado sobre el que se encadenó el primer asiento del staging. */
        private String baseHash;
    }

    private final InMemoryTransactionRunner tx;
    private final ClockPort clock;
    private final List<JournalEntry> committed = new ArrayList<>();

    public InMemoryLedgerRepository(InMemoryTransactionRunner tx, ClockPort clock) {
        this.tx = Objects.requireNonNull(tx, "tx");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public JournalEntry append(EntryDraft draft) {
        Objects.requireNonNull(draft, "draft");
        return tx.write(this, ws -> tx.read(this, ignored -> {
            JournalEntry last = lastOf(ws);
            if (ws.staged.isEmpty()) {
                ws.baseHash = last == null ? JournalEntry.GENESIS_HASH : last.hash();
            }
            long sequence = last == null ? 1 : last.sequence() + 1;
            String previousHash = last == null ? JournalEntry.GENESIS_HASH : last.hash();
            JournalEntry entry = JournalEntry.seal(sequence, clock.now(), draft, previousHash);
            ws.staged.add(entry);
            return entry;
        }));
    }

    @Override
    public List<JournalEntry> recent(int limit) {
        if (limit < 0) {
            throw new IllegalArgumentException("limit < 0");
        }
        return tx.read(this, ws -> {
            List<JournalEntry> result = new ArrayList<>(Math.min(limit, 1024));
            if (ws != null) {
                for (int i = ws.staged.size() - 1; i >= 0 && result.size() < limit; i--) {
                    result.add(ws.staged.get(i));
                }
                if (ws.cleared) {
                    return result;
                }
            }
            for (int i = committed.size() - 1; i >= 0 && result.size() < limit; i--) {
                result.add(committed.get(i));
            }
            return result;
        });
    }

    @Override
    public IntegrityReport verify() {
        return tx.read(this, ws -> DoubleEntryLedger.verify(view(ws)));
    }

    @Override
    public void reset() {
        tx.write(this, ws -> {
            ws.cleared = true;
            ws.staged.clear();
            return null;
        });
    }

    private JournalEntry lastOf(Workspace ws) {
        if (!ws.staged.isEmpty()) {
            return ws.staged.getLast();
        }
        if (ws.cleared || committed.isEmpty()) {
            return null;
        }
        return committed.getLast();
    }

    private List<JournalEntry> view(Workspace ws) {
        if (ws == null) {
            return committed;
        }
        List<JournalEntry> all = new ArrayList<>(ws.cleared ? List.of() : committed);
        all.addAll(ws.staged);
        return all;
    }

    @Override
    public Workspace begin() {
        return new Workspace();
    }

    @Override
    public void validate(Workspace ws) {
        if (ws.cleared || ws.staged.isEmpty()) {
            return;
        }
        String tail = committed.isEmpty() ? JournalEntry.GENESIS_HASH : committed.getLast().hash();
        if (!tail.equals(ws.baseHash)) {
            throw new IllegalStateException("Conflicto de escritura en el diario: otro escritor confirmó asientos "
                    + "durante la transacción");
        }
    }

    @Override
    public void commit(Workspace ws) {
        if (ws.cleared) {
            committed.clear();
        }
        committed.addAll(ws.staged);
    }
}
