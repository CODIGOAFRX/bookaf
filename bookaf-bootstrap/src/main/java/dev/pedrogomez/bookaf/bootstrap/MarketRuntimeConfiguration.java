package dev.pedrogomez.bookaf.bootstrap;

import dev.pedrogomez.bookaf.adapter.out.marketsim.MarketMakerSimulator;
import dev.pedrogomez.bookaf.application.port.in.CancelOrderUseCase;
import dev.pedrogomez.bookaf.application.port.in.GetLedgerAuditUseCase;
import dev.pedrogomez.bookaf.application.port.in.GetOrderBookUseCase;
import dev.pedrogomez.bookaf.application.port.in.ManageChaosUseCase;
import dev.pedrogomez.bookaf.application.port.in.MarketHousekeepingUseCase;
import dev.pedrogomez.bookaf.application.port.in.StreamEventsUseCase;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderUseCase;
import dev.pedrogomez.bookaf.application.port.out.MarketDataFeed;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

/** Simulador de market makers, siembra de la demo al arrancar y housekeeping del mercado. */
@Configuration(proxyBeanMethods = false)
public class MarketRuntimeConfiguration {

    private static boolean cli(Environment environment) {
        return environment.acceptsProfiles(Profiles.of("cli"));
    }

    @Bean
    MarketSimulatorLifecycle marketSimulatorLifecycle(SubmitOrderUseCase submit, CancelOrderUseCase cancel,
                                                      GetOrderBookUseCase books, StreamEventsUseCase events,
                                                      Environment environment) {
        MarketMakerSimulator simulator = new MarketMakerSimulator(submit, cancel, books, events,
                MarketMakerSimulator.Config.DEFAULT);
        return new MarketSimulatorLifecycle(simulator, !cli(environment));
    }

    /** El simulador como puerto {@code MarketDataFeed} (lo envuelve el trazador). */
    @Bean
    MarketDataFeed marketDataFeed(MarketSimulatorLifecycle lifecycle) {
        return lifecycle.simulator();
    }

    @Bean
    DemoInitializer demoInitializer(ManageChaosUseCase chaos, GetLedgerAuditUseCase audit, Environment environment) {
        return new DemoInitializer(chaos, audit, environment.acceptsProfiles(Profiles.of("postgres")));
    }

    @Bean
    HousekeepingScheduler housekeepingScheduler(MarketHousekeepingUseCase housekeeping, Environment environment) {
        return new HousekeepingScheduler(housekeeping, !cli(environment));
    }
}
