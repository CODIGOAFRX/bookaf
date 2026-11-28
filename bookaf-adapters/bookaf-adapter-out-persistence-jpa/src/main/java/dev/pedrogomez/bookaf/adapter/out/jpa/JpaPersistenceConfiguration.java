package dev.pedrogomez.bookaf.adapter.out.jpa;

import dev.pedrogomez.bookaf.adapter.out.jpa.entity.OrderEntity;
import dev.pedrogomez.bookaf.adapter.out.jpa.repository.AccountJpaRepository;
import dev.pedrogomez.bookaf.adapter.out.jpa.repository.BookJpaRepository;
import dev.pedrogomez.bookaf.adapter.out.jpa.repository.IdempotencyKeyJpaRepository;
import dev.pedrogomez.bookaf.adapter.out.jpa.repository.LedgerEntryJpaRepository;
import dev.pedrogomez.bookaf.adapter.out.jpa.repository.OrderJpaRepository;
import dev.pedrogomez.bookaf.adapter.out.jpa.repository.TradeJpaRepository;
import dev.pedrogomez.bookaf.application.port.out.AccountRepository;
import dev.pedrogomez.bookaf.application.port.out.ClockPort;
import dev.pedrogomez.bookaf.application.port.out.EventPublisher;
import dev.pedrogomez.bookaf.application.port.out.IdempotencyStore;
import dev.pedrogomez.bookaf.application.port.out.LedgerRepository;
import dev.pedrogomez.bookaf.application.port.out.OrderBookRepository;
import dev.pedrogomez.bookaf.application.port.out.SequencePort;
import dev.pedrogomez.bookaf.application.port.out.TradeRepository;
import dev.pedrogomez.bookaf.application.port.out.TransactionRunner;
import dev.pedrogomez.bookaf.domain.breaker.BreakerConfig;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.orm.jpa.SharedEntityManagerCreator;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;

/**
 * Cableado del adaptador PostgreSQL. Expone como beans las ocho implementaciones de puertos {@code out}
 * (tipadas por su interfaz de puerto). No lleva {@code @Profile}: la importa bootstrap bajo el perfil
 * {@code postgres}. El {@code DataSource}, el {@code EntityManagerFactory}, el {@code JpaTransactionManager} y
 * Flyway los pone la autoconfiguración de Spring Boot.
 *
 * <p>Si el contexto no define un {@link ClockPort}, se usa el reloj del sistema.
 */
@Configuration(proxyBeanMethods = false)
@EntityScan(basePackageClasses = OrderEntity.class)
@EnableJpaRepositories(basePackageClasses = OrderJpaRepository.class)
public class JpaPersistenceConfiguration {

    private static EntityManager shared(EntityManagerFactory emf) {
        return SharedEntityManagerCreator.createSharedEntityManager(emf);
    }

    private static ClockPort clock(ObjectProvider<ClockPort> clock) {
        return clock.getIfAvailable(() -> Instant::now);
    }

    private static JsonMapper jsonMapper() {
        return JsonMapper.builder().build();
    }

    @Bean
    OrderBookRepository jpaOrderBookRepository(EntityManagerFactory emf, PlatformTransactionManager tm,
                                               BookJpaRepository books, OrderJpaRepository orders) {
        return new JpaOrderBookRepository(shared(emf), tm, books, orders, BreakerConfig.DEFAULT);
    }

    @Bean
    LedgerRepository jpaLedgerRepository(EntityManagerFactory emf, PlatformTransactionManager tm,
                                         LedgerEntryJpaRepository entries, ObjectProvider<ClockPort> clock) {
        return new JpaLedgerRepository(shared(emf), tm, entries, clock(clock));
    }

    @Bean
    AccountRepository jpaAccountRepository(EntityManagerFactory emf, PlatformTransactionManager tm,
                                           AccountJpaRepository accounts) {
        return new JpaAccountRepository(shared(emf), tm, accounts);
    }

    @Bean
    IdempotencyStore jpaIdempotencyStore(EntityManagerFactory emf, PlatformTransactionManager tm,
                                         IdempotencyKeyJpaRepository keys, ObjectProvider<ClockPort> clock) {
        return new JpaIdempotencyStore(shared(emf), tm, keys, jsonMapper(), clock(clock));
    }

    @Bean
    TradeRepository jpaTradeRepository(EntityManagerFactory emf, PlatformTransactionManager tm,
                                       TradeJpaRepository trades) {
        return new JpaTradeRepository(shared(emf), tm, trades);
    }

    @Bean
    SequencePort jpaSequencePort(EntityManagerFactory emf, PlatformTransactionManager tm) {
        return new JpaSequencePort(shared(emf), tm);
    }

    @Bean
    TransactionRunner springTransactionRunner(PlatformTransactionManager tm) {
        return new SpringTransactionRunner(tm);
    }

    @Bean
    EventPublisher outboxEventPublisher(EntityManagerFactory emf, PlatformTransactionManager tm) {
        return new OutboxEventPublisher(shared(emf), tm, jsonMapper());
    }
}
