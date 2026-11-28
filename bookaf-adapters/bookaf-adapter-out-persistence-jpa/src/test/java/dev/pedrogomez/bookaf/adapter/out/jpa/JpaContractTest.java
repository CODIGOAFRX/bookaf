package dev.pedrogomez.bookaf.adapter.out.jpa;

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
import dev.pedrogomez.bookaf.application.port.out.TransactionRunner;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** Las suites de contrato de los puertos {@code out} contra las implementaciones JPA sobre PostgreSQL 17 real. */
@SpringBootTest(classes = JpaTestApplication.class)
@DisplayName("Adaptador JPA frente a las suites de contrato")
class JpaContractTest extends PostgresTestSupport {

    @Autowired
    OrderBookRepository books;
    @Autowired
    LedgerRepository ledger;
    @Autowired
    AccountRepository accounts;
    @Autowired
    IdempotencyStore idempotency;
    @Autowired
    TradeRepository trades;
    @Autowired
    SequencePort sequencePort;
    @Autowired
    TransactionRunner tx;

    @Nested
    class OrderBooks extends OrderBookRepositoryContract {
        @Override
        protected OrderBookRepository createRepository() {
            return books;
        }
    }

    @Nested
    class Ledger extends LedgerRepositoryContract {
        @Override
        protected LedgerRepository createRepository() {
            return ledger;
        }
    }

    @Nested
    class Accounts extends AccountRepositoryContract {
        @Override
        protected AccountRepository createRepository() {
            return accounts;
        }
    }

    @Nested
    class Idempotency extends IdempotencyStoreContract {
        @Override
        protected IdempotencyStore createStore() {
            return idempotency;
        }
    }

    @Nested
    class Trades extends TradeRepositoryContract {
        @Override
        protected TradeRepository createRepository() {
            return trades;
        }
    }

    @Nested
    class Sequences extends SequencePortContract {
        @Override
        protected SequencePort createSequencePort() {
            return sequencePort;
        }
    }

    @Nested
    class Transactions extends TransactionRunnerContract {
        @Override
        protected TransactionalFixture createFixture() {
            return new TransactionalFixture(tx, accounts, ledger, books, trades, idempotency);
        }
    }
}
