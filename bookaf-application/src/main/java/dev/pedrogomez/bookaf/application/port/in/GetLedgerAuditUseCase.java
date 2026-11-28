package dev.pedrogomez.bookaf.application.port.in;

import dev.pedrogomez.bookaf.domain.ledger.IntegrityReport;
import dev.pedrogomez.bookaf.domain.ledger.JournalEntry;

import java.util.List;

public interface GetLedgerAuditUseCase {

    /** Asientos más recientes primero. */
    List<JournalEntry> recentEntries(int limit);

    IntegrityReport integrity();

    List<AccountView> accounts();
}
