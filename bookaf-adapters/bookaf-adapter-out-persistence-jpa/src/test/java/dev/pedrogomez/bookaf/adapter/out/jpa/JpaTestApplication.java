package dev.pedrogomez.bookaf.adapter.out.jpa;

import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Import;

/** Contexto mínimo de test: autoconfiguración de DataSource, JPA y Flyway + la configuración del adaptador. */
@SpringBootConfiguration
@EnableAutoConfiguration
@Import(JpaPersistenceConfiguration.class)
class JpaTestApplication {
}
