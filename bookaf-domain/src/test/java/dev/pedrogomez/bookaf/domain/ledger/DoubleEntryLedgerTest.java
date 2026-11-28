package dev.pedrogomez.bookaf.domain.ledger;

import dev.pedrogomez.bookaf.domain.shared.AccountId;
import dev.pedrogomez.bookaf.domain.shared.Money;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static dev.pedrogomez.bookaf.domain.Fixtures.ALICE;
import static dev.pedrogomez.bookaf.domain.Fixtures.BKAF;
import static dev.pedrogomez.bookaf.domain.Fixtures.BOB;
import static dev.pedrogomez.bookaf.domain.Fixtures.T0;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DoubleEntryLedgerTest {

    private static final AccountId SYSTEM = AccountId.of("SYSTEM");
    private final DoubleEntryLedger ledger = new DoubleEntryLedger(() -> T0);

    private static EntryDraft deposit(AccountId owner, String eur) {
        return SeedDeposits.depositFor(owner, Money.of(eur), Map.of(), SYSTEM).orElseThrow();
    }

    private static BigDecimal d(String v) {
        return new BigDecimal(v);
    }

    @Test
    void asientoDescuadradoSeRechazaPorActivo() {
        assertThatThrownBy(() -> new EntryDraft(EntryKind.ADJUSTMENT, "x", Optional.empty(), List.of(
                Posting.debit(LedgerAccount.cash(ALICE), d("10.00")),
                Posting.credit(LedgerAccount.cash(BOB), d("9.99")))))
                .isInstanceOf(UnbalancedEntryException.class)
                .extracting("code").isEqualTo("UNBALANCED_ENTRY");

        // Cuadra en EUR pero no en BKAF.
        assertThatThrownBy(() -> new EntryDraft(EntryKind.ADJUSTMENT, "x", Optional.empty(), List.of(
                Posting.debit(LedgerAccount.cash(ALICE), d("10.00")),
                Posting.credit(LedgerAccount.cash(BOB), d("10.00")),
                Posting.debit(LedgerAccount.securities(ALICE, BKAF), d("3")),
                Posting.credit(LedgerAccount.securities(BOB, BKAF), d("2")))))
                .isInstanceOf(UnbalancedEntryException.class);

        // Σ total coincide (10 = 10) pero entre activos distintos: no cuadra.
        assertThatThrownBy(() -> new EntryDraft(EntryKind.ADJUSTMENT, "x", Optional.empty(), List.of(
                Posting.debit(LedgerAccount.securities(ALICE, BKAF), d("10")),
                Posting.credit(LedgerAccount.equity(SYSTEM, "EUR"), d("10.00")))))
                .isInstanceOf(UnbalancedEntryException.class);
    }

    @Test
    void necesitaAlMenosDosApuntes() {
        assertThatThrownBy(() -> new EntryDraft(EntryKind.ADJUSTMENT, "x", Optional.empty(),
                List.of(Posting.debit(LedgerAccount.cash(ALICE), d("1.00")))))
                .isInstanceOf(UnbalancedEntryException.class);
    }

    @Test
    void apuntesValidanImporteYEscala() {
        assertThatThrownBy(() -> Posting.debit(LedgerAccount.cash(ALICE), d("0"))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Posting.debit(LedgerAccount.cash(ALICE), d("-1"))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Posting.debit(LedgerAccount.cash(ALICE), d("1.001"))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Posting.debit(LedgerAccount.securities(ALICE, BKAF), d("1.5"))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Posting(LedgerAccount.cash(ALICE), Direction.DEBIT, d("1"), "BKAF"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(Posting.debit(LedgerAccount.cash(ALICE), d("1")).amount()).isEqualTo(d("1.00"));
    }

    @Test
    void postAsignaSecuenciaYEncadenaHashes() {
        JournalEntry e1 = ledger.post(deposit(ALICE, "100.00"));
        JournalEntry e2 = ledger.post(deposit(BOB, "50.00"));
        assertThat(e1.sequence()).isEqualTo(1);
        assertThat(e1.id().value()).isEqualTo("J-1");
        assertThat(e1.previousHash()).isEqualTo(JournalEntry.GENESIS_HASH);
        assertThat(e2.sequence()).isEqualTo(2);
        assertThat(e2.previousHash()).isEqualTo(e1.hash());
        assertThat(e1.hash()).hasSize(64).matches("[0-9a-f]+").isNotEqualTo(e2.hash());
        assertThat(e1.hashMatches()).isTrue();
        assertThat(ledger.recent(1)).containsExactly(e2);
        assertThat(ledger.recent(5)).containsExactly(e2, e1);
    }

    @Test
    void elHashEsDeterministaYTruncaAMicrosegundos() {
        Instant nanos = T0.plusNanos(123_456_789);
        DoubleEntryLedger a = new DoubleEntryLedger(() -> nanos);
        DoubleEntryLedger b = new DoubleEntryLedger(() -> nanos.minusNanos(789));
        assertThat(a.post(deposit(ALICE, "1.00")).hash()).isEqualTo(b.post(deposit(ALICE, "1.00")).hash());
    }

    @Test
    void verifyIntegroConTotalesPorActivo() {
        ledger.post(deposit(ALICE, "100.00"));
        ledger.post(SeedDeposits.depositFor(BOB, Money.ZERO, Map.of(BKAF, 7L), SYSTEM).orElseThrow());
        IntegrityReport report = ledger.verify();
        assertThat(report.ok()).isTrue();
        assertThat(report.balanced()).isTrue();
        assertThat(report.chainIntact()).isTrue();
        assertThat(report.entries()).isEqualTo(2);
        assertThat(report.firstBrokenSequence()).isEmpty();
        assertThat(report.totalDebits()).containsEntry("EUR", d("100.00")).containsEntry("BKAF", d("7"));
        assertThat(report.totalCredits()).containsEntry("EUR", d("100.00")).containsEntry("BKAF", d("7"));
        assertThat(ledger.balanceOf(LedgerAccount.cash(ALICE))).isEqualByComparingTo("100.00");
        assertThat(ledger.balanceOf(LedgerAccount.equity(SYSTEM, "EUR"))).isEqualByComparingTo("-100.00");
        assertThat(ledger.balanceOf(LedgerAccount.securities(BOB, BKAF))).isEqualByComparingTo("7");
    }

    @Test
    void ledgerVacioEsIntegro() {
        assertThat(ledger.verify().ok()).isTrue();
        assertThat(ledger.verify().entries()).isZero();
    }

    private List<JournalEntry> cuatroAsientos() {
        ledger.post(deposit(ALICE, "100.00"));
        ledger.post(deposit(BOB, "200.00"));
        ledger.post(deposit(ALICE, "300.00"));
        ledger.post(deposit(BOB, "400.00"));
        return new ArrayList<>(ledger.entries());
    }

    private static JournalEntry conImporte(JournalEntry e, String amount) {
        List<Posting> postings = e.postings().stream()
                .map(p -> new Posting(p.account(), p.direction(), new BigDecimal(amount), p.asset()))
                .toList();
        return new JournalEntry(e.id(), e.sequence(), e.postedAt(), e.kind(), e.description(), e.tradeId(),
                postings, e.previousHash(), e.hash());
    }

    @Test
    void verifyDetectaUnImporteManipuladoYDaLaPrimeraSecuenciaRota() {
        List<JournalEntry> entries = cuatroAsientos();
        entries.set(2, conImporte(entries.get(2), "999.00"));
        IntegrityReport report = DoubleEntryLedger.verify(entries);
        assertThat(report.chainIntact()).isFalse();
        assertThat(report.firstBrokenSequence()).contains(3L);
        assertThat(report.ok()).isFalse();
    }

    @Test
    void verifyDetectaUnHashReescritoPorqueRompeElEnlaceSiguiente() {
        List<JournalEntry> entries = cuatroAsientos();
        JournalEntry manipulado = conImporte(entries.get(1), "999.00");
        String hashNuevo = manipulado.recomputeHash();
        entries.set(1, new JournalEntry(manipulado.id(), manipulado.sequence(), manipulado.postedAt(), manipulado.kind(),
                manipulado.description(), manipulado.tradeId(), manipulado.postings(), manipulado.previousHash(), hashNuevo));
        IntegrityReport report = DoubleEntryLedger.verify(entries);
        assertThat(report.firstBrokenSequence()).contains(3L);
    }

    @Test
    void verifyDetectaBorradosYReordenaciones() {
        List<JournalEntry> borrado = cuatroAsientos();
        borrado.remove(1);
        assertThat(DoubleEntryLedger.verify(borrado).firstBrokenSequence()).contains(3L);

        List<JournalEntry> reordenado = new ArrayList<>(ledger.entries());
        JournalEntry tmp = reordenado.get(0);
        reordenado.set(0, reordenado.get(1));
        reordenado.set(1, tmp);
        assertThat(DoubleEntryLedger.verify(reordenado).firstBrokenSequence()).contains(2L);
    }

    @Test
    void ofReconstruyeSinResellarYSigueEncadenando() {
        List<JournalEntry> entries = cuatroAsientos();
        DoubleEntryLedger rebuilt = DoubleEntryLedger.of(entries, () -> T0);
        JournalEntry e5 = rebuilt.post(deposit(ALICE, "1.00"));
        assertThat(e5.sequence()).isEqualTo(5);
        assertThat(e5.previousHash()).isEqualTo(entries.getLast().hash());
        assertThat(rebuilt.verify().ok()).isTrue();
    }

    @Test
    void depositosSemillaContraEquityDelSistema() {
        EntryDraft draft = SeedDeposits.depositFor(ALICE, Money.of("5.00"), Map.of(BKAF, 2L), SYSTEM).orElseThrow();
        assertThat(draft.kind()).isEqualTo(EntryKind.DEPOSIT);
        assertThat(draft.postings()).containsExactlyInAnyOrder(
                Posting.debit(LedgerAccount.cash(ALICE), d("5.00")),
                Posting.credit(LedgerAccount.equity(SYSTEM, "EUR"), d("5.00")),
                Posting.debit(LedgerAccount.securities(ALICE, BKAF), d("2")),
                Posting.credit(LedgerAccount.equity(SYSTEM, "BKAF"), d("2")));
        assertThat(SeedDeposits.depositFor(ALICE, Money.ZERO, Map.of(), SYSTEM)).isEmpty();
        assertThatThrownBy(() -> SeedDeposits.depositFor(ALICE, Money.of("-1"), Map.of(), SYSTEM))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
