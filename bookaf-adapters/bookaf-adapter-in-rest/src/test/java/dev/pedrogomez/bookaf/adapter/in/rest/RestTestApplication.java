package dev.pedrogomez.bookaf.adapter.in.rest;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

/** Configuración mínima para los slices {@code @WebMvcTest} del adaptador. */
@SpringBootApplication
class RestTestApplication {

    @Bean
    SystemInfo systemInfo() {
        return new SystemInfo("memory", "memoria", "0.1.0-test");
    }
}
