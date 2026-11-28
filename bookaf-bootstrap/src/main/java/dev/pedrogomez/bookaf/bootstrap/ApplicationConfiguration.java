package dev.pedrogomez.bookaf.bootstrap;

import dev.pedrogomez.bookaf.adapter.in.rest.SystemInfo;
import dev.pedrogomez.bookaf.adapter.out.memory.SystemClock;
import dev.pedrogomez.bookaf.application.port.in.CancelOrderUseCase;
import dev.pedrogomez.bookaf.application.port.in.GetLedgerAuditUseCase;
import dev.pedrogomez.bookaf.application.port.in.GetOrderBookUseCase;
import dev.pedrogomez.bookaf.application.port.in.ManageChaosUseCase;
import dev.pedrogomez.bookaf.application.port.in.MarketHousekeepingUseCase;
import dev.pedrogomez.bookaf.application.port.in.ReplayMarketUseCase;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderUseCase;
import dev.pedrogomez.bookaf.application.port.out.AccountRepository;
import dev.pedrogomez.bookaf.application.port.out.ClockPort;
import dev.pedrogomez.bookaf.application.port.out.EventPublisher;
import dev.pedrogomez.bookaf.application.port.out.IdempotencyStore;
import dev.pedrogomez.bookaf.application.port.out.LedgerRepository;
import dev.pedrogomez.bookaf.application.port.out.MarketDataFeed;
import dev.pedrogomez.bookaf.application.port.out.OrderBookRepository;
import dev.pedrogomez.bookaf.application.port.out.SequencePort;
import dev.pedrogomez.bookaf.application.port.out.TradeRepository;
import dev.pedrogomez.bookaf.application.port.out.TransactionRunner;
import dev.pedrogomez.bookaf.application.service.ChaosService;
import dev.pedrogomez.bookaf.application.service.DemoSeed;
import dev.pedrogomez.bookaf.application.service.EventHub;
import dev.pedrogomez.bookaf.application.service.MarketHousekeepingService;
import dev.pedrogomez.bookaf.application.service.OrderService;
import dev.pedrogomez.bookaf.application.service.QueryService;
import dev.pedrogomez.bookaf.application.service.ReplayService;
import dev.pedrogomez.bookaf.application.service.Sequencer;
import dev.pedrogomez.bookaf.application.service.TradingConfig;
import dev.pedrogomez.bookaf.bootstrap.trace.PortTracer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

/**
 * Servicios de aplicación creados a mano (no llevan anotaciones). Los puertos de entrada con varias interfaces se
 * exponen trazados, un bean por interfaz; el resto de puertos los envuelve {@code PortTracingPostProcessor}.
 */
@Configuration(proxyBeanMethods = false)
public class ApplicationConfiguration {

    @Bean
    Sequencer sequencer() {
        return new Sequencer();
    }

    /** {@code StreamEventsUseCase} + {@code RelayEventsUseCase}: no se trazan (evita ruido y recursión). */
    @Bean
    EventHub eventHub() {
        return new EventHub();
    }

    @Bean
    TradingConfig tradingConfig() {
        return TradingConfig.DEFAULT;
    }

    @Bean
    DemoSeed demoSeed() {
        return new DemoSeed();
    }

    /** Reloj común a los dos perfiles (no se traza). */
    @Bean
    ClockPort clockPort() {
        return new SystemClock();
    }

    @Bean
    CoreServices coreServices(OrderBookRepository books, AccountRepository accounts, LedgerRepository ledger,
                              TradeRepository trades, IdempotencyStore idempotency, SequencePort sequences,
                              TransactionRunner tx, EventPublisher events, ClockPort clock, Sequencer sequencer,
                              TradingConfig config) {
        return new CoreServices(
                new OrderService(books, accounts, ledger, trades, idempotency, sequences, tx, events, clock, sequencer,
                        config),
                new QueryService(books, accounts, ledger, trades, clock));
    }

    @Bean
    SubmitOrderUseCase submitOrderUseCase(CoreServices core, PortTracer tracer) {
        return tracer.wrap(SubmitOrderUseCase.class, core.orders());
    }

    @Bean
    CancelOrderUseCase cancelOrderUseCase(CoreServices core, PortTracer tracer) {
        return tracer.wrap(CancelOrderUseCase.class, core.orders());
    }

    @Bean
    GetOrderBookUseCase getOrderBookUseCase(CoreServices core, PortTracer tracer) {
        return tracer.wrap(GetOrderBookUseCase.class, core.queries());
    }

    @Bean
    GetLedgerAuditUseCase getLedgerAuditUseCase(CoreServices core, PortTracer tracer) {
        return tracer.wrap(GetLedgerAuditUseCase.class, core.queries());
    }

    @Bean
    ManageChaosUseCase manageChaosUseCase(SubmitOrderUseCase submit, CancelOrderUseCase cancel,
                                          OrderBookRepository books, AccountRepository accounts,
                                          LedgerRepository ledger, TradeRepository trades,
                                          IdempotencyStore idempotency, MarketDataFeed feed, EventPublisher events,
                                          TransactionRunner tx, ClockPort clock, Sequencer sequencer, DemoSeed seed) {
        return new ChaosService(submit, cancel, books, accounts, ledger, trades, idempotency, feed, events, tx, clock,
                sequencer, seed);
    }

    @Bean
    ReplayMarketUseCase replayMarketUseCase(SubmitOrderUseCase submit) {
        return new ReplayService(submit);
    }

    @Bean
    MarketHousekeepingUseCase marketHousekeepingUseCase(OrderBookRepository books, TransactionRunner tx,
                                                        EventPublisher events, ClockPort clock, Sequencer sequencer,
                                                        TradingConfig config) {
        return new MarketHousekeepingService(books, tx, events, clock, sequencer, config);
    }

    @Bean
    SystemInfo systemInfo(Environment environment, @Value("${bookaf.version:desarrollo}") String version) {
        boolean postgres = environment.acceptsProfiles(Profiles.of("postgres"));
        return new SystemInfo(postgres ? "postgres" : "memory", postgres ? "postgresql" : "memoria", version);
    }
}
