package dev.pedrogomez.bookaf.application.contract;

import dev.pedrogomez.bookaf.application.port.out.AccountRepository;
import dev.pedrogomez.bookaf.application.port.out.IdempotencyStore;
import dev.pedrogomez.bookaf.application.port.out.LedgerRepository;
import dev.pedrogomez.bookaf.application.port.out.OrderBookRepository;
import dev.pedrogomez.bookaf.application.port.out.TradeRepository;
import dev.pedrogomez.bookaf.application.port.out.TransactionRunner;
import dev.pedrogomez.bookaf.domain.account.Account;
import dev.pedrogomez.bookaf.domain.book.OrderBook;
import dev.pedrogomez.bookaf.domain.ledger.JournalEntry;
import dev.pedrogomez.bookaf.domain.order.Side;
import dev.pedrogomez.bookaf.domain.shared.Money;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Objects;

import static dev.pedrogomez.bookaf.application.contract.ContractFixtures.ALICE;
import static dev.pedrogomez.bookaf.application.contract.ContractFixtures.BKAF;
import static dev.pedrogomez.bookaf.application.contract.ContractFixtures.BOB;
import static dev.pedrogomez.bookaf.application.contract.ContractFixtures.T0;
import static dev.pedrogomez.bookaf.application.contract.ContractFixtures.account;
import static dev.pedrogomez.bookaf.application.contract.ContractFixtures.deposit;
import static dev.pedrogomez.bookaf.application.contract.ContractFixtures.limit;
import static dev.pedrogomez.bookaf.application.contract.ContractFixtures.submitResult;
import static dev.pedrogomez.bookaf.application.contract.ContractFixtures.trade;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Contrato de {@link TransactionRunner}: todo o nada. Si el {@code Supplier} lanza, nada de lo escrito dentro es
 * visible después (en ningún repositorio) y la excepción sale sin envolver.
 */
public abstract class TransactionRunnerContract {

    /** El runner y los repositorios que participan en sus transacciones. */
    public record TransactionalFixture(TransactionRunner tx, AccountRepository accounts, LedgerRepository ledger,
                                       OrderBookRepository books, TradeRepository trades, IdempotencyStore idempotency) {
        public TransactionalFixture {
            Objects.requireNonNull(tx, "tx");
            Objects.requireNonNull(accounts, "accounts");
            Objects.requireNonNull(ledger, "ledger");
            Objects.requireNonNull(books, "books");
            Objects.requireNonNull(trades, "trades");
            Objects.requireNonNull(idempotency, "idempotency");
        }
    }

    protected TransactionalFixture f;

    protected abstract TransactionalFixture createFixture();

    private static final class Boom extends RuntimeException {
        Boom() {
            super("fallo provocado por el test");
        }
    }

    @BeforeEach
    void setUpFixture() {
        f = createFixture();
        f.tx().inTransaction(() -> {
            f.accounts().reset();
            f.ledger().reset();
            f.books().resetAll(ContractFixtures.openingPrices());
            f.trades().reset();
            f.idempotency().reset();
            return null;
        });
    }

    @Test
    @DisplayName("devuelve el valor del Supplier")
    void returnsValue() {
        assertThat(f.tx().inTransaction(() -> 42)).isEqualTo(42);
    }

    @Test
    @DisplayName("lo confirmado es visible después")
    void committedWritesAreVisible() {
        f.tx().inTransaction(() -> {
            f.accounts().save(account(ALICE, "10.00"));
            return f.ledger().append(deposit(ALICE, "10.00"));
        });

        assertThat(f.accounts().find(ALICE)).isPresent();
        assertThat(f.ledger().recent(10)).hasSize(1);
    }

    @Test
    @DisplayName("dentro de la transacción se leen las propias escrituras y el diario encadena")
    void readsOwnWrites() {
        f.tx().inTransaction(() -> {
            f.accounts().save(account(ALICE, "10.00"));
            assertThat(f.accounts().find(ALICE)).hasValueSatisfying(a -> assertThat(a.cash()).isEqualTo(Money.of("10.00")));
            JournalEntry first = f.ledger().append(deposit(ALICE, "10.00"));
            JournalEntry second = f.ledger().append(deposit(BOB, "5.00"));
            assertThat(second.sequence()).isEqualTo(first.sequence() + 1);
            assertThat(second.previousHash()).isEqualTo(first.hash());
            return null;
        });
        assertThat(f.ledger().verify().ok()).isTrue();
    }

    @Test
    @DisplayName("la excepción del Supplier se propaga tal cual")
    void propagatesSameException() {
        Boom boom = new Boom();
        assertThatThrownBy(() -> f.tx().inTransaction(() -> {
            throw boom;
        })).isSameAs(boom);
    }

    @Test
    @DisplayName("si el Supplier lanza, no queda nada de lo escrito en ningún repositorio")
    void rollsBackEverything() {
        assertThatThrownBy(() -> f.tx().inTransaction(() -> {
            f.accounts().save(account(ALICE, "10.00"));
            f.ledger().append(deposit(ALICE, "10.00"));
            OrderBook book = f.books().load(BKAF);
            book.submit(limit(1, ALICE, BKAF, Side.BUY, "99.00", 5), T0);
            f.books().save(book);
            f.trades().saveAll(List.of(trade(1, BKAF, "100.00", 1)));
            f.idempotency().save("k", "h", submitResult(1));
            throw new Boom();
        })).isInstanceOf(Boom.class);

        assertThat(f.accounts().find(ALICE)).isEmpty();
        assertThat(f.ledger().recent(10)).isEmpty();
        assertThat(f.books().load(BKAF).openOrders()).isEmpty();
        assertThat(f.trades().recent(BKAF, 10)).isEmpty();
        assertThat(f.idempotency().find("k")).isEmpty();
    }

    @Test
    @DisplayName("un rollback conserva lo confirmado antes y la cadena sigue íntegra")
    void rollbackKeepsPreviousState() {
        f.tx().inTransaction(() -> {
            f.accounts().save(account(ALICE, "10.00"));
            return f.ledger().append(deposit(ALICE, "10.00"));
        });

        assertThatThrownBy(() -> f.tx().inTransaction(() -> {
            Account alice = f.accounts().find(ALICE).orElseThrow();
            f.accounts().save(Account.rehydrate(ALICE, alice.displayName(), alice.risk(), Money.of("999.00"),
                    alice.positions(), List.of()));
            f.ledger().append(deposit(BOB, "5.00"));
            throw new Boom();
        })).isInstanceOf(Boom.class);

        assertThat(f.accounts().find(ALICE)).hasValueSatisfying(a -> assertThat(a.cash()).isEqualTo(Money.of("10.00")));
        assertThat(f.ledger().recent(10)).hasSize(1);
        JournalEntry next = f.tx().inTransaction(() -> f.ledger().append(deposit(BOB, "5.00")));
        assertThat(next.sequence()).isEqualTo(2);
        assertThat(f.ledger().verify().ok()).isTrue();
    }
}
