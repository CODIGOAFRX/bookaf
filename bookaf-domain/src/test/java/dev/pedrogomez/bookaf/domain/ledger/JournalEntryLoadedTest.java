package dev.pedrogomez.bookaf.domain.ledger;

import dev.pedrogomez.bookaf.domain.shared.AccountId;
import dev.pedrogomez.bookaf.domain.shared.Money;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Asientos rehidratados desde persistencia: un descuadre manipulado se informa, no revienta la verificación. */
class JournalEntryLoadedTest {

    private static final Instant T0 = Instant.parse("2026-11-28T09:00:00Z");
    private static final AccountId ALICE = AccountId.of("ALICE");
    private static final AccountId SYSTEM = AccountId.of("SYSTEM");

    private static EntryDraft deposit(String eur) {
        return SeedDeposits.depositFor(ALICE, Money.of(eur), Map.of(), SYSTEM).orElseThrow();
    }

    /** Copia el asiento con el primer apunte cambiado de importe: el asiento queda descuadrado. */
    private static List<Posting> descuadrados(JournalEntry e) {
        List<Posting> postings = new ArrayList<>(e.postings());
        Posting first = postings.getFirst();
        postings.set(0, new Posting(first.account(), first.direction(), new BigDecimal("999.00"), first.asset()));
        return postings;
    }

    @Test
    void elConstructorSigueRechazandoUnAsientoDescuadrado() {
        DoubleEntryLedger ledger = new DoubleEntryLedger(() -> T0);
        JournalEntry e = ledger.post(deposit("100.00"));
        assertThatThrownBy(() -> new JournalEntry(e.id(), e.sequence(), e.postedAt(), e.kind(), e.description(),
                e.tradeId(), descuadrados(e), e.previousHash(), e.hash()))
                .isInstanceOf(UnbalancedEntryException.class);
    }

    @Test
    void unAsientoCargadoYDescuadradoDaBalancedFalseYLaPrimeraSecuenciaRota() {
        DoubleEntryLedger ledger = new DoubleEntryLedger(() -> T0);
        ledger.post(deposit("100.00"));
        ledger.post(deposit("200.00"));
        ledger.post(deposit("300.00"));
        List<JournalEntry> entries = new ArrayList<>(ledger.entries());
        JournalEntry e = entries.get(1);
        JournalEntry manipulado = JournalEntry.loaded(e.id(), e.sequence(), e.postedAt(), e.kind(), e.description(),
                e.tradeId(), descuadrados(e), e.previousHash(), e.hash());
        entries.set(1, manipulado);

        assertThat(manipulado.isBalanced()).isFalse();
        IntegrityReport report = DoubleEntryLedger.verify(entries);
        assertThat(report.balanced()).isFalse();
        assertThat(report.chainIntact()).isFalse();
        assertThat(report.firstBrokenSequence()).contains(2L);
        assertThat(report.ok()).isFalse();
    }

    @Test
    void unAsientoCargadoIntactoEsIgualAlOriginal() {
        DoubleEntryLedger ledger = new DoubleEntryLedger(() -> T0);
        JournalEntry e = ledger.post(deposit("100.00"));
        JournalEntry loaded = JournalEntry.loaded(e.id(), e.sequence(), e.postedAt(), e.kind(), e.description(),
                e.tradeId(), e.postings(), e.previousHash(), e.hash());
        assertThat(loaded).isEqualTo(e);
        assertThat(loaded.isBalanced()).isTrue();
        assertThat(DoubleEntryLedger.verify(List.of(loaded)).ok()).isTrue();
    }
}
