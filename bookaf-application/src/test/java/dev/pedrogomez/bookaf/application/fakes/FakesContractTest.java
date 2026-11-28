package dev.pedrogomez.bookaf.application.fakes;

import dev.pedrogomez.bookaf.application.contract.AccountRepositoryContract;
import dev.pedrogomez.bookaf.application.contract.IdempotencyStoreContract;
import dev.pedrogomez.bookaf.application.contract.LedgerRepositoryContract;
import dev.pedrogomez.bookaf.application.contract.OrderBookRepositoryContract;
import dev.pedrogomez.bookaf.application.contract.SequencePortContract;
import dev.pedrogomez.bookaf.application.contract.TradeRepositoryContract;
import dev.pedrogomez.bookaf.application.contract.TransactionRunnerContract;
import dev.pedrogomez.bookaf.application.port.out.AccountRepository;
import dev.pedrogomez.bookaf.application.port.out.IdempotencyStore;
import dev.pedrogomez.bookaf.application.port.out.LedgerRepository;
import dev.pedrogomez.bookaf.application.port.out.OrderBookRepository;
import dev.pedrogomez.bookaf.application.port.out.SequencePort;
import dev.pedrogomez.bookaf.application.port.out.TradeRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;

/** Las suites de contrato pasan contra los dobles: así se comprueba también que las suites son coherentes. */
@DisplayName("Dobles en memoria frente a las suites de contrato")
class FakesContractTest {

    @Nested
    class OrderBooks extends OrderBookRepositoryContract {
        @Override
        protected OrderBookRepository createRepository() {
            return new FakeOrderBookRepository();
        }
    }

    @Nested
    class Ledger extends LedgerRepositoryContract {
        @Override
        protected LedgerRepository createRepository() {
            return new FakeLedgerRepository(new FakeClock());
        }
    }

    @Nested
    class Accounts extends AccountRepositoryContract {
        @Override
        protected AccountRepository createRepository() {
            return new FakeAccountRepository();
        }
    }

    @Nested
    class Idempotency extends IdempotencyStoreContract {
        @Override
        protected IdempotencyStore createStore() {
            return new FakeIdempotencyStore();
        }
    }

    @Nested
    class Trades extends TradeRepositoryContract {
        @Override
        protected TradeRepository createRepository() {
            return new FakeTradeRepository();
        }
    }

    @Nested
    class Sequences extends SequencePortContract {
        @Override
        protected SequencePort createSequencePort() {
            return new FakeSequencePort();
        }
    }

    @Nested
    class Transactions extends TransactionRunnerContract {
        @Override
        protected TransactionalFixture createFixture() {
            FakeAccountRepository accounts = new FakeAccountRepository();
            FakeLedgerRepository ledger = new FakeLedgerRepository(new FakeClock());
            FakeOrderBookRepository books = new FakeOrderBookRepository();
            FakeTradeRepository trades = new FakeTradeRepository();
            FakeIdempotencyStore idempotency = new FakeIdempotencyStore();
            FakeTransactionRunner tx = new FakeTransactionRunner(accounts, ledger, books, trades, idempotency);
            return new TransactionalFixture(tx, accounts, ledger, books, trades, idempotency);
        }
    }
}
