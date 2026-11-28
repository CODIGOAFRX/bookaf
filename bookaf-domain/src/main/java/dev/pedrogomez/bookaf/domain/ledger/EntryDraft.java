package dev.pedrogomez.bookaf.domain.ledger;

import dev.pedrogomez.bookaf.domain.shared.TradeId;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Asiento pendiente de contabilizar: el ledger le asigna secuencia, fecha y hash. Ya se valida el cuadre. */
public record EntryDraft(EntryKind kind, String description, Optional<TradeId> tradeId, List<Posting> postings) {

    public EntryDraft {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(description, "description");
        Objects.requireNonNull(tradeId, "tradeId");
        postings = List.copyOf(postings);
        Balancing.requireBalanced(postings);
    }
}
