package dev.pedrogomez.bookaf.adapter.out.outbox;

import dev.pedrogomez.bookaf.application.port.in.RelayEventsUseCase;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

import javax.sql.DataSource;
import java.time.Duration;

/**
 * Expone el {@link OutboxRelay} como bean que arranca con el contexto y se para al cerrarlo. Sin {@code @Profile}:
 * la importa bootstrap bajo el perfil {@code postgres}. Usa el {@code DataSource} y el gestor de transacciones del
 * contexto (con JPA, el {@code JpaTransactionManager}, que comparte la conexión con {@link JdbcClient}).
 *
 * <p>Propiedades opcionales: {@code bookaf.outbox.poll-interval-ms} (por defecto {@code 100}) y
 * {@code bookaf.outbox.batch-size} (por defecto {@code 100}).
 */
@Configuration(proxyBeanMethods = false)
public class OutboxRelayConfiguration {

    @Bean(initMethod = "start", destroyMethod = "stop")
    OutboxRelay outboxRelay(DataSource dataSource, PlatformTransactionManager transactionManager,
                            RelayEventsUseCase relay,
                            @Value("${bookaf.outbox.poll-interval-ms:100}") long pollIntervalMillis,
                            @Value("${bookaf.outbox.batch-size:100}") int batchSize) {
        return new OutboxRelay(JdbcClient.create(dataSource), transactionManager, relay,
                Duration.ofMillis(pollIntervalMillis), batchSize);
    }
}
