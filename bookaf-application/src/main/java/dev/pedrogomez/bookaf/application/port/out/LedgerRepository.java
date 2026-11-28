package dev.pedrogomez.bookaf.application.port.out;

import dev.pedrogomez.bookaf.domain.ledger.EntryDraft;
import dev.pedrogomez.bookaf.domain.ledger.IntegrityReport;
import dev.pedrogomez.bookaf.domain.ledger.JournalEntry;

import java.util.List;

/** Libro diario append-only. */
public interface LedgerRepository {

    /** Contabiliza el borrador: siguiente secuencia (desde 1) y hash encadenado con el último asiento. */
    JournalEntry append(EntryDraft draft);

    /** Asientos más recientes primero. */
    List<JournalEntry> recent(int limit);

    IntegrityReport verify();

    /** Vacía el diario (solo para el reset de demo); la secuencia vuelve a 1. */
    void reset();
}
