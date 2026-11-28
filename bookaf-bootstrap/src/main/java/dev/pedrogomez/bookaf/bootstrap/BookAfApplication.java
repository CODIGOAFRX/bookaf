package dev.pedrogomez.bookaf.bootstrap;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Profiles;

/**
 * Arranque de BookAF. Escanea solo los adaptadores de entrada (controladores, WebSocket, CLI) y bootstrap; los
 * adaptadores de salida se cablean a mano según el perfil ({@code memory} por defecto o {@code postgres}).
 * Con el perfil {@code cli} ejecuta el comando y sale con su código.
 */
@SpringBootApplication(scanBasePackages = {"dev.pedrogomez.bookaf.adapter.in", "dev.pedrogomez.bookaf.bootstrap"})
public class BookAfApplication {

    public static void main(String[] args) {
        ConfigurableApplicationContext context = SpringApplication.run(BookAfApplication.class, args);
        if (context.getEnvironment().acceptsProfiles(Profiles.of("cli"))) {
            System.exit(SpringApplication.exit(context));
        }
    }
}
