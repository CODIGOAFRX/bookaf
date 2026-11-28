package dev.pedrogomez.bookaf.bootstrap;

import dev.pedrogomez.bookaf.adapter.out.memory.InMemoryAccountRepository;
import dev.pedrogomez.bookaf.adapter.out.memory.InMemoryEventPublisher;
import dev.pedrogomez.bookaf.adapter.out.memory.InMemoryIdempotencyStore;
import dev.pedrogomez.bookaf.adapter.out.memory.InMemoryLedgerRepository;
import dev.pedrogomez.bookaf.adapter.out.memory.InMemoryOrderBookRepository;
import dev.pedrogomez.bookaf.adapter.out.memory.InMemorySequencePort;
import dev.pedrogomez.bookaf.adapter.out.memory.InMemoryTradeRepository;
import dev.pedrogomez.bookaf.adapter.out.memory.InMemoryTransactionRunner;
import dev.pedrogomez.bookaf.application.port.in.RelayEventsUseCase;
import dev.pedrogomez.bookaf.application.port.out.AccountRepository;
import dev.pedrogomez.bookaf.application.port.out.ClockPort;
import dev.pedrogomez.bookaf.application.port.out.EventPublisher;
import dev.pedrogomez.bookaf.application.port.out.IdempotencyStore;
import dev.pedrogomez.bookaf.application.port.out.LedgerRepository;
import dev.pedrogomez.bookaf.application.port.out.OrderBookRepository;
import dev.pedrogomez.bookaf.application.port.out.SequencePort;
import dev.pedrogomez.bookaf.application.port.out.TradeRepository;
import dev.pedrogomez.bookaf.application.port.out.TransactionRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * Perfil {@code memory} (el de por defecto). Se activa con cualquier perfil que no sea {@code postgres}, así que
 * {@code --spring.profiles.active=cli} también usa memoria. Todos los repositorios comparten un único
 * {@link InMemoryTransactionRunner}.
 */
@Configuration(proxyBeanMethods = false)
@Profile("!postgres")
public class MemoryPersistenceConfiguration {

    /** Las piezas en memoria sin envolver; cada puerto se expone abajo como bean propio (y se traza). */
    public record MemoryStore(InMemoryTransactionRunner tx, InMemoryOrderBookRepository books,
                              InMemoryAccountRepository accounts, InMemoryLedgerRepository ledger,
                              InMemoryTradeRepository trades, InMemoryIdempotencyStore idempotency,
                              InMemorySequencePort sequences, InMemoryEventPublisher events) {
    }

    @Bean
    MemoryStore memoryStore(ClockPort clock, RelayEventsUseCase relay) {
        InMemoryTransactionRunner tx = new InMemoryTransactionRunner();
        return new MemoryStore(tx, new InMemoryOrderBookRepository(tx), new InMemoryAccountRepository(tx),
                new InMemoryLedgerRepository(tx, clock), new InMemoryTradeRepository(tx),
                new InMemoryIdempotencyStore(tx), new InMemorySequencePort(), new InMemoryEventPublisher(tx, relay));
    }

    @Bean
    TransactionRunner transactionRunner(MemoryStore store) {
        return store.tx();
    }

    @Bean
    OrderBookRepository orderBookRepository(MemoryStore store) {
        return store.books();
    }

    @Bean
    AccountRepository accountRepository(MemoryStore store) {
        return store.accounts();
    }

    @Bean
    LedgerRepository ledgerRepository(MemoryStore store) {
        return store.ledger();
    }

    @Bean
    TradeRepository tradeRepository(MemoryStore store) {
        return store.trades();
    }

    @Bean
    IdempotencyStore idempotencyStore(MemoryStore store) {
        return store.idempotency();
    }

    @Bean
    SequencePort sequencePort(MemoryStore store) {
        return store.sequences();
    }

    @Bean
    EventPublisher eventPublisher(MemoryStore store) {
        return store.events();
    }
}
