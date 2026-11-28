package dev.pedrogomez.bookaf.adapter.out.jpa;

import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * PostgreSQL 17 en Testcontainers, compartido por todas las clases de test del módulo: se arranca una vez por JVM
 * (patrón singleton) para que el contexto de Spring cacheado siga apuntando a un contenedor vivo. Ryuk lo para al
 * terminar.
 *
 * <p>Sin Docker, {@code @Testcontainers(disabledWithoutDocker = true)} (heredada por las subclases) desactiva las
 * clases enteras y el bloque estático no intenta arrancar nada, así que {@code mvn verify} pasa sin Docker.
 */
@Testcontainers(disabledWithoutDocker = true)
abstract class PostgresTestSupport {

    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    static {
        if (DockerClientFactory.instance().isDockerAvailable()) {
            POSTGRES.start();
        }
    }
}
