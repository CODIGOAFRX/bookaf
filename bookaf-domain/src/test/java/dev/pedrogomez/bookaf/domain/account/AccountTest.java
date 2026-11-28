package dev.pedrogomez.bookaf.domain.account;

import dev.pedrogomez.bookaf.domain.ledger.LedgerAccount;
import dev.pedrogomez.bookaf.domain.ledger.Posting;
import dev.pedrogomez.bookaf.domain.shared.AccountId;
import dev.pedrogomez.bookaf.domain.shared.Money;
import dev.pedrogomez.bookaf.domain.shared.OrderId;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static dev.pedrogomez.bookaf.domain.Fixtures.ALICE;
import static dev.pedrogomez.bookaf.domain.Fixtures.BKAF;
import static dev.pedrogomez.bookaf.domain.Fixtures.BOB;
import static dev.pedrogomez.bookaf.domain.Fixtures.account;
import static dev.pedrogomez.bookaf.domain.Fixtures.demoRisk;
import static dev.pedrogomez.bookaf.domain.Fixtures.eur;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AccountTest {

    private static final OrderId O1 = OrderId.of("O-1");
    private static final OrderId O2 = OrderId.of("O-2");

    private static BigDecimal d(String v) {
        return new BigDecimal(v);
    }

    @Test
    void applyMueveEfectivoYPosicionesSoloDeSuTitular() {
        Account alice = new Account(ALICE, "Alice", demoRisk());
        alice.apply(Posting.debit(LedgerAccount.cash(ALICE), d("100.00")));
        alice.apply(Posting.credit(LedgerAccount.cash(ALICE), d("30.25")));
        alice.apply(Posting.debit(LedgerAccount.securities(ALICE, BKAF), d("5")));
        alice.apply(Posting.credit(LedgerAccount.securities(ALICE, BKAF), d("2")));
        alice.apply(Posting.debit(LedgerAccount.cash(BOB), d("999.00")));
        alice.apply(Posting.credit(LedgerAccount.equity(ALICE, "EUR"), d("50.00")));
        assertThat(alice.cash()).isEqualTo(eur("69.75"));
        assertThat(alice.position(BKAF)).isEqualTo(3);

        alice.apply(Posting.credit(LedgerAccount.securities(ALICE, BKAF), d("3")));
        assertThat(alice.positions()).doesNotContainKey(BKAF);
    }

    @Test
    void lasFeesDeLaCasaSeProyectanComoEfectivo() {
        AccountId house = AccountId.of("HOUSE");
        Account casa = new Account(house, "Casa", RiskProfile.none());
        casa.apply(Posting.debit(LedgerAccount.fees(house), d("0.40")));
        assertThat(casa.cash()).isEqualTo(eur("0.40"));
    }

    @Test
    void reservasBloqueanEfectivoTitulosYExposicion() {
        Account a = account(ALICE, "1000.00", 10, demoRisk());
        a.reserve(new Reservation(O1, eur("300.50"), BKAF, 0, eur("300.00")));
        a.reserve(new Reservation(O2, Money.ZERO, BKAF, 4, eur("400.00")));
        assertThat(a.availableCash()).isEqualTo(eur("699.50"));
        assertThat(a.availableShares(BKAF)).isEqualTo(6);
        assertThat(a.openExposure()).isEqualTo(eur("700.00"));
        assertThat(a.cash()).isEqualTo(eur("1000.00"));
        assertThatThrownBy(() -> a.reserve(new Reservation(O1, Money.ZERO, BKAF, 0, Money.ZERO)))
                .isInstanceOf(IllegalStateException.class);

        assertThat(a.release(O1)).isPresent();
        assertThat(a.release(O1)).isEmpty();
        assertThat(a.availableCash()).isEqualTo(eur("1000.00"));
    }

    @Test
    void ajusteTrasEjecucionSustituyeOLibera() {
        Account a = account(ALICE, "1000.00", 0, demoRisk());
        a.reserve(new Reservation(O1, eur("500.25"), BKAF, 0, eur("500.00")));
        a.adjustReservationAfterFill(new Reservation(O1, eur("200.10"), BKAF, 0, eur("200.00")));
        assertThat(a.availableCash()).isEqualTo(eur("799.90"));
        a.adjustReservationAfterFill(new Reservation(O1, Money.ZERO, BKAF, 0, Money.ZERO));
        assertThat(a.reservations()).isEmpty();
        assertThatThrownBy(() -> a.adjustReservationAfterFill(new Reservation(O2, Money.ZERO, BKAF, 0, Money.ZERO)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void reservaNoAdmiteNegativos() {
        assertThatThrownBy(() -> new Reservation(O1, eur("-0.01"), BKAF, 0, Money.ZERO)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Reservation(O1, Money.ZERO, BKAF, -1, Money.ZERO)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void copiaIndependiente() {
        Account a = account(ALICE, "10.00", 1, demoRisk());
        Account copia = a.copy();
        copia.apply(Posting.debit(LedgerAccount.cash(ALICE), d("5.00")));
        copia.reserve(new Reservation(O1, eur("1.00"), BKAF, 0, eur("1.00")));
        assertThat(a.cash()).isEqualTo(eur("10.00"));
        assertThat(a.reservations()).isEmpty();
    }
}
