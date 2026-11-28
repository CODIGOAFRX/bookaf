package dev.pedrogomez.bookaf.adapter.out.jpa;

import dev.pedrogomez.bookaf.adapter.out.jpa.entity.LedgerEntryEntity;
import dev.pedrogomez.bookaf.adapter.out.jpa.entity.PostingEmbeddable;
import dev.pedrogomez.bookaf.domain.ledger.Direction;
import dev.pedrogomez.bookaf.domain.ledger.EntryKind;
import dev.pedrogomez.bookaf.domain.ledger.JournalEntry;
import dev.pedrogomez.bookaf.domain.ledger.LedgerAccount;
import dev.pedrogomez.bookaf.domain.ledger.LedgerAccountKind;
import dev.pedrogomez.bookaf.domain.ledger.Posting;
import dev.pedrogomez.bookaf.domain.shared.AccountId;
import dev.pedrogomez.bookaf.domain.shared.EntryId;
import dev.pedrogomez.bookaf.domain.shared.TradeId;

import java.util.List;
import java.util.Optional;

/** Traducción entre {@link JournalEntry} (dominio) y {@link LedgerEntryEntity} (JPA). */
final class LedgerMapper {

    private LedgerMapper() {
    }

    static LedgerEntryEntity toEntity(JournalEntry entry) {
        List<PostingEmbeddable> postings = entry.postings().stream()
                .map(p -> new PostingEmbeddable(p.account().owner().value(), p.account().kind().name(), p.asset(),
                        p.direction().name(), p.amount()))
                .toList();
        return new LedgerEntryEntity(entry.sequence(), entry.id().value(), entry.postedAt(), entry.kind().name(),
                entry.description(), entry.tradeId().map(TradeId::value).orElse(null), entry.previousHash(),
                entry.hash(), postings);
    }

    /** El hash se lee tal cual: si la fila se hubiera manipulado, {@link JournalEntry#hashMatches()} lo delata. */
    static JournalEntry toDomain(LedgerEntryEntity e) {
        List<Posting> postings = e.getPostings().stream().map(LedgerMapper::toDomain).toList();
        return JournalEntry.loaded(EntryId.of(e.getEntryId()), e.getSequence(), e.getPostedAt(),
                EntryKind.valueOf(e.getKind()), e.getDescription(), Optional.ofNullable(e.getTradeId()).map(TradeId::of),
                postings, e.getPreviousHash(), e.getHash());
    }

    private static Posting toDomain(PostingEmbeddable p) {
        LedgerAccount account = new LedgerAccount(AccountId.of(p.getOwner()),
                LedgerAccountKind.valueOf(p.getAccountKind()), p.getAsset());
        return new Posting(account, Direction.valueOf(p.getDirection()), p.getAmount(), p.getAsset());
    }
}
