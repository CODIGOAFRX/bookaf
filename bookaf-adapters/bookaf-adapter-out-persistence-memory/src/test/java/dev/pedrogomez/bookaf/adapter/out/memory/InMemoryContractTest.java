package dev.pedrogomez.bookaf.adapter.out.memory;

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

/** Los adaptadores en memoria frente a todas las suites de contrato de la aplicación. */
@DisplayName("Persistencia en memoria frente a las suites de contrato")
class InMemoryContractTest {

    private static final SystemClock CLOCK = new SystemClock();

    @Nested
    class OrderBooks extends OrderBookRepositoryContract {
        @Override
        protected OrderBookRepository createRepository() {
            return new InMemoryOrderBookRepository(new InMemoryTransactionRunner());
        }
    }

    @Nested
    class Ledger extends LedgerRepositoryContract {
        @Override
        protected LedgerRepository createRepository() {
            return new InMemoryLedgerRepository(new InMemoryTransactionRunner(), CLOCK);
        }
    }

    @Nested
    class Accounts extends AccountRepositoryContract {
        @Override
        protected AccountRepository createRepository() {
            return new InMemoryAccountRepository(new InMemoryTransactionRunner());
        }
    }

    @Nested
    class Idempotency extends IdempotencyStoreContract {
        @Override
        protected IdempotencyStore createStore() {
            return new InMemoryIdempotencyStore(new InMemoryTransactionRunner());
        }
    }

    @Nested
    class Trades extends TradeRepositoryContract {
        @Override
        protected TradeRepository createRepository() {
            return new InMemoryTradeRepository(new InMemoryTransactionRunner());
        }
    }

    @Nested
    class Sequences extends SequencePortContract {
        @Override
        protected SequencePort createSequencePort() {
            return new InMemorySequencePort();
        }
    }

    @Nested
    class Transactions extends TransactionRunnerContract {
        @Override
        protected TransactionalFixture createFixture() {
            InMemoryTransactionRunner tx = new InMemoryTransactionRunner();
            return new TransactionalFixture(tx, new InMemoryAccountRepository(tx),
                    new InMemoryLedgerRepository(tx, CLOCK), new InMemoryOrderBookRepository(tx),
                    new InMemoryTradeRepository(tx), new InMemoryIdempotencyStore(tx));
        }
    }
}
