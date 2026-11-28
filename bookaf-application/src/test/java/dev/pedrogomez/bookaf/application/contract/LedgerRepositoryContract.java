package dev.pedrogomez.bookaf.application.contract;

import dev.pedrogomez.bookaf.application.port.out.LedgerRepository;
import dev.pedrogomez.bookaf.domain.ledger.EntryDraft;
import dev.pedrogomez.bookaf.domain.ledger.EntryKind;
import dev.pedrogomez.bookaf.domain.ledger.IntegrityReport;
import dev.pedrogomez.bookaf.domain.ledger.JournalEntry;
import dev.pedrogomez.bookaf.domain.shared.EntryId;
import dev.pedrogomez.bookaf.domain.shared.TradeId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static dev.pedrogomez.bookaf.application.contract.ContractFixtures.ALICE;
import static dev.pedrogomez.bookaf.application.contract.ContractFixtures.BOB;
import static dev.pedrogomez.bookaf.application.contract.ContractFixtures.deposit;
import static dev.pedrogomez.bookaf.application.contract.ContractFixtures.tradeEntry;
import static org.assertj.core.api.Assertions.assertThat;

/** Contrato de {@link LedgerRepository}. */
public abstract class LedgerRepositoryContract {

    protected LedgerRepository repository;

    protected abstract LedgerRepository createRepository();

    @BeforeEach
    void setUpRepository() {
        repository = createRepository();
        repository.reset();
    }

    @Test
    @DisplayName("un diario vacío está íntegro")
    void emptyLedgerIsIntact() {
        IntegrityReport report = repository.verify();
        assertThat(report.entries()).isZero();
        assertThat(report.balanced()).isTrue();
        assertThat(report.chainIntact()).isTrue();
        assertThat(report.firstBrokenSequence()).isEmpty();
        assertThat(repository.recent(10)).isEmpty();
    }

    @Test
    @DisplayName("append asigna secuencias desde 1 y encadena los hashes")
    void appendAssignsSequenceAndChainsHashes() {
        JournalEntry first = repository.append(deposit(ALICE, "1000.00"));
        JournalEntry second = repository.append(deposit(BOB, "500.00"));

        assertThat(first.sequence()).isEqualTo(1);
        assertThat(first.id()).isEqualTo(EntryId.next(1));
        assertThat(first.previousHash()).isEqualTo(JournalEntry.GENESIS_HASH);
        assertThat(second.sequence()).isEqualTo(2);
        assertThat(second.previousHash()).isEqualTo(first.hash());
        assertThat(first.hashMatches()).isTrue();
        assertThat(second.hashMatches()).isTrue();
    }

    @Test
    @DisplayName("recent devuelve los más nuevos primero y respeta el límite, con todo su contenido")
    void recentNewestFirst() {
        EntryDraft trade = tradeEntry(7);
        repository.append(deposit(ALICE, "1000.00"));
        repository.append(deposit(BOB, "500.00"));
        JournalEntry third = repository.append(trade);

        List<JournalEntry> recent = repository.recent(2);
        assertThat(recent).extracting(JournalEntry::sequence).containsExactly(3L, 2L);
        JournalEntry loaded = recent.getFirst();
        assertThat(loaded).isEqualTo(third);
        assertThat(loaded.kind()).isEqualTo(EntryKind.TRADE);
        assertThat(loaded.tradeId()).contains(TradeId.next(7));
        assertThat(loaded.description()).isEqualTo(trade.description());
        assertThat(loaded.postings()).containsExactlyElementsOf(trade.postings());
        assertThat(loaded.hashMatches()).isTrue();
        assertThat(repository.recent(10)).hasSize(3);
    }

    @Test
    @DisplayName("verify cuadra por activo tras varios asientos")
    void verifyBalancesPerAsset() {
        repository.append(deposit(ALICE, "1000.00"));
        repository.append(tradeEntry(1));

        IntegrityReport report = repository.verify();
        assertThat(report.ok()).isTrue();
        assertThat(report.entries()).isEqualTo(2);
        assertThat(report.totalDebits().keySet()).containsExactlyInAnyOrder("EUR", "BKAF");
        report.totalDebits().forEach((asset, debit) ->
                assertThat(debit).isEqualByComparingTo(report.totalCredits().get(asset)));
        assertThat(report.totalDebits().get("BKAF")).isEqualByComparingTo(new BigDecimal("14"));
    }

    @Test
    @DisplayName("reset vacía el diario y la secuencia vuelve a 1")
    void resetRestartsSequence() {
        repository.append(deposit(ALICE, "1000.00"));
        repository.append(deposit(BOB, "500.00"));

        repository.reset();

        assertThat(repository.recent(10)).isEmpty();
        JournalEntry first = repository.append(deposit(BOB, "1.00"));
        assertThat(first.sequence()).isEqualTo(1);
        assertThat(first.previousHash()).isEqualTo(JournalEntry.GENESIS_HASH);
        assertThat(repository.verify().ok()).isTrue();
    }
}
