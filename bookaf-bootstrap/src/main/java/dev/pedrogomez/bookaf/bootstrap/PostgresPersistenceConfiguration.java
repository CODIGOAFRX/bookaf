package dev.pedrogomez.bookaf.bootstrap;

import dev.pedrogomez.bookaf.adapter.out.jpa.JpaPersistenceConfiguration;
import dev.pedrogomez.bookaf.adapter.out.outbox.OutboxRelayConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Profile;

/**
 * Perfil {@code postgres}: los ocho puertos de salida (repositorios, transacciones y {@code EventPublisher} con
 * outbox) los da {@link JpaPersistenceConfiguration}, y el relay del outbox {@link OutboxRelayConfiguration}.
 */
@Configuration(proxyBeanMethods = false)
@Profile("postgres")
@Import({JpaPersistenceConfiguration.class, OutboxRelayConfiguration.class})
public class PostgresPersistenceConfiguration {
}
