package dev.pedrogomez.bookaf.adapter.in.ws;

import dev.pedrogomez.bookaf.application.port.in.GetOrderBookUseCase;
import dev.pedrogomez.bookaf.application.port.in.StreamEventsUseCase;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderUseCase;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

import java.util.Arrays;

/**
 * Registro del endpoint {@code /ws/market}. Por defecto solo admite el mismo origen; se pueden añadir orígenes (o
 * patrones como {@code https://*.pedrogomez.dev}) con {@code bookaf.ws.allowed-origins}, separados por comas.
 * Solo se activa en aplicaciones web (no en la CLI).
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@EnableWebSocket
public class MarketWebSocketConfig implements WebSocketConfigurer {

    public static final String PATH = "/ws/market";

    private final MarketWebSocketHandler handler;
    private final String[] allowedOrigins;

    public MarketWebSocketConfig(SubmitOrderUseCase submit, GetOrderBookUseCase books, StreamEventsUseCase events,
                                 @Value("${bookaf.ws.allowed-origins:}") String allowedOrigins) {
        this.handler = new MarketWebSocketHandler(submit, books, events);
        this.allowedOrigins = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .toArray(String[]::new);
    }

    @Bean(destroyMethod = "close")
    public MarketWebSocketHandler marketWebSocketHandler() {
        return handler;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        var registration = registry.addHandler(handler, PATH);
        if (allowedOrigins.length > 0) {
            registration.setAllowedOriginPatterns(allowedOrigins);
        }
    }
}
