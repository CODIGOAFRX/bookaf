package dev.pedrogomez.bookaf.application.contract;

import dev.pedrogomez.bookaf.application.port.out.AccountRepository;
import dev.pedrogomez.bookaf.domain.account.Account;
import dev.pedrogomez.bookaf.domain.account.RiskProfile;
import dev.pedrogomez.bookaf.domain.shared.AccountId;
import dev.pedrogomez.bookaf.domain.shared.Money;
import dev.pedrogomez.bookaf.domain.shared.OrderId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;

import static dev.pedrogomez.bookaf.application.contract.ContractFixtures.ALICE;
import static dev.pedrogomez.bookaf.application.contract.ContractFixtures.BKAF;
import static dev.pedrogomez.bookaf.application.contract.ContractFixtures.BOB;
import static dev.pedrogomez.bookaf.application.contract.ContractFixtures.NOVA;
import static dev.pedrogomez.bookaf.application.contract.ContractFixtures.account;
import static dev.pedrogomez.bookaf.application.contract.ContractFixtures.buyReservation;
import static dev.pedrogomez.bookaf.application.contract.ContractFixtures.sellReservation;
import static org.assertj.core.api.Assertions.assertThat;

/** Contrato de {@link AccountRepository}. */
public abstract class AccountRepositoryContract {

    protected AccountRepository repository;

    protected abstract AccountRepository createRepository();

    @BeforeEach
    void setUpRepository() {
        repository = createRepository();
        repository.reset();
    }

    @Test
    @DisplayName("find de una cuenta inexistente está vacío")
    void missingAccount() {
        assertThat(repository.find(AccountId.of("NADIE"))).isEmpty();
    }

    @Test
    @DisplayName("save + find conserva saldo, posiciones, reservas y perfil de riesgo")
    void roundTrip() {
        Account original = account(ALICE, "1234.56");
        original.reserve(buyReservation(1, "200.10", "200.00"));
        original.reserve(sellReservation(2, 30, "3000.00"));
        repository.save(original);

        Account loaded = repository.find(ALICE).orElseThrow();
        assertThat(loaded.id()).isEqualTo(ALICE);
        assertThat(loaded.displayName()).isEqualTo(original.displayName());
        assertThat(loaded.cash()).isEqualTo(Money.of("1234.56"));
        assertThat(loaded.positions()).containsEntry(BKAF, 500L).containsEntry(NOVA, 20L).hasSize(2);
        assertThat(loaded.reservations()).containsOnlyKeys(OrderId.next(1), OrderId.next(2));
        assertThat(loaded.reservation(OrderId.next(1))).contains(buyReservation(1, "200.10", "200.00"));
        assertThat(loaded.reservation(OrderId.next(2))).contains(sellReservation(2, 30, "3000.00"));
        assertThat(loaded.availableCash()).isEqualTo(Money.of("1034.46"));
        assertThat(loaded.availableShares(BKAF)).isEqualTo(470);
        assertThat(loaded.risk()).isEqualTo(original.risk());
    }

    @Test
    @DisplayName("un perfil sin fat-finger y de market maker se conserva")
    void riskProfileWithoutFatFinger() {
        RiskProfile mm = new RiskProfile(Money.of("50000000.00"), Optional.empty(), true);
        repository.save(Account.rehydrate(BOB, "MM", mm, Money.of("10.00"), java.util.Map.of(), java.util.List.of()));

        Account loaded = repository.find(BOB).orElseThrow();
        assertThat(loaded.risk().fatFingerThreshold()).isEmpty();
        assertThat(loaded.risk().marketMaker()).isTrue();
        assertThat(loaded.risk().maxExposure()).isEqualTo(Money.of("50000000.00"));
        assertThat(loaded.positions()).isEmpty();
    }

    @Test
    @DisplayName("save sustituye el estado completo, también las reservas liberadas")
    void saveOverwrites() {
        Account account = account(ALICE, "100.00");
        account.reserve(buyReservation(1, "50.00", "49.00"));
        repository.save(account);

        Account changed = repository.find(ALICE).orElseThrow();
        changed.release(OrderId.next(1));
        repository.save(Account.rehydrate(ALICE, changed.displayName(), changed.risk(), Money.of("80.00"),
                java.util.Map.of(BKAF, 3L), java.util.List.copyOf(changed.reservations().values())));

        Account loaded = repository.find(ALICE).orElseThrow();
        assertThat(loaded.reservations()).isEmpty();
        assertThat(loaded.cash()).isEqualTo(Money.of("80.00"));
        assertThat(loaded.positions()).containsExactly(java.util.Map.entry(BKAF, 3L));
    }

    @Test
    @DisplayName("all devuelve todas las cuentas ordenadas por id")
    void allOrderedById() {
        repository.save(account(BOB, "1.00"));
        repository.save(account(ALICE, "2.00"));

        assertThat(repository.all()).extracting(Account::id).containsExactly(ALICE, BOB);
    }

    @Test
    @DisplayName("reset borra todas las cuentas")
    void resetClears() {
        repository.save(account(ALICE, "1.00"));
        repository.reset();
        assertThat(repository.all()).isEmpty();
        assertThat(repository.find(ALICE)).isEmpty();
    }

    @Test
    @DisplayName("los importes negativos y la fracción del fat-finger se conservan exactos")
    void exactDecimals() {
        RiskProfile risk = new RiskProfile(Money.of("10.00"), Optional.of(new BigDecimal("0.0375")), false);
        repository.save(Account.rehydrate(ALICE, "Negativa", risk, Money.of("-0.01"), java.util.Map.of(), java.util.List.of()));

        Account loaded = repository.find(ALICE).orElseThrow();
        assertThat(loaded.cash()).isEqualTo(Money.of("-0.01"));
        assertThat(loaded.risk().fatFingerThreshold()).hasValueSatisfying(t ->
                assertThat(t).isEqualByComparingTo("0.0375"));
    }
}
