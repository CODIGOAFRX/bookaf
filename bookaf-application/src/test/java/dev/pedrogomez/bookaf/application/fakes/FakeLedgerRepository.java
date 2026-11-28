package dev.pedrogomez.bookaf.application.fakes;

import dev.pedrogomez.bookaf.application.port.out.ClockPort;
import dev.pedrogomez.bookaf.application.port.out.LedgerRepository;
import dev.pedrogomez.bookaf.domain.ledger.DoubleEntryLedger;
import dev.pedrogomez.bookaf.domain.ledger.EntryDraft;
import dev.pedrogomez.bookaf.domain.ledger.IntegrityReport;
import dev.pedrogomez.bookaf.domain.ledger.JournalEntry;

import java.util.List;

public final class FakeLedgerRepository implements LedgerRepository, TxParticipant {

    private final ClockPort clock;
    private DoubleEntryLedger ledger;

    public FakeLedgerRepository(ClockPort clock) {
        this.clock = clock;
        this.ledger = new DoubleEntryLedger(clock::now);
    }

    @Override
    public JournalEntry append(EntryDraft draft) {
        return ledger.post(draft);
    }

    @Override
    public List<JournalEntry> recent(int limit) {
        return ledger.recent(limit);
    }

    @Override
    public IntegrityReport verify() {
        return ledger.verify();
    }

    @Override
    public void reset() {
        ledger = new DoubleEntryLedger(clock::now);
    }

    public List<JournalEntry> entries() {
        return ledger.entries();
    }

    @Override
    public Object snapshot() {
        return ledger.entries();
    }

    @Override
    @SuppressWarnings("unchecked")
    public void restore(Object snapshot) {
        ledger = DoubleEntryLedger.of((List<JournalEntry>) snapshot, clock::now);
    }
}
