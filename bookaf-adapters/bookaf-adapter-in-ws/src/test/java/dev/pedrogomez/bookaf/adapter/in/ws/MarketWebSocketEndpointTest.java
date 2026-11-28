package dev.pedrogomez.bookaf.adapter.in.ws;

import dev.pedrogomez.bookaf.application.port.in.GetOrderBookUseCase;
import dev.pedrogomez.bookaf.application.port.in.StreamEventsUseCase;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderUseCase;
import dev.pedrogomez.bookaf.application.port.in.Subscription;
import dev.pedrogomez.bookaf.domain.book.BookSnapshot;
import dev.pedrogomez.bookaf.domain.breaker.MarketStatus;
import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Ticker;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.net.URI;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        classes = MarketWebSocketEndpointTest.TestApp.class,
        properties = "bookaf.ws.allowed-origins=https://*.pedrogomez.dev")
class MarketWebSocketEndpointTest {

    @SpringBootApplication
    static class TestApp {
        @Bean
        SubmitOrderUseCase submit() {
            return mock(SubmitOrderUseCase.class);
        }

        @Bean
        GetOrderBookUseCase books() {
            GetOrderBookUseCase books = mock(GetOrderBookUseCase.class);
            when(books.snapshot(any(), anyInt())).thenReturn(new BookSnapshot(Ticker.of("BKAF"), List.of(), List.of(),
                    Optional.of(Price.of("100.00")), Optional.empty(), MarketStatus.OPEN, Optional.empty()));
            return books;
        }

        @Bean
        StreamEventsUseCase events() {
            StreamEventsUseCase events = mock(StreamEventsUseCase.class);
            when(events.subscribe(any())).thenReturn(Mockito.mock(Subscription.class));
            return events;
        }
    }

    @LocalServerPort
    int port;

    private WebSocketSession connect(BlockingQueue<String> inbox, String origin) throws Exception {
        WebSocketHttpHeaders headers = new WebSocketHttpHeaders();
        if (origin != null) {
            headers.setOrigin(origin);
        }
        return new StandardWebSocketClient().execute(new TextWebSocketHandler() {
            @Override
            protected void handleTextMessage(WebSocketSession session, TextMessage message) {
                inbox.add(message.getPayload());
            }
        }, headers, URI.create("ws://localhost:" + port + MarketWebSocketConfig.PATH)).get(5, TimeUnit.SECONDS);
    }

    @Test
    @DisplayName("/ws/market acepta el mismo origen y responde a subscribe con la foto del libro")
    void sameOriginSubscribe() throws Exception {
        BlockingQueue<String> inbox = new LinkedBlockingQueue<>();
        WebSocketSession session = connect(inbox, "http://localhost:" + port);
        session.sendMessage(new TextMessage("{\"type\":\"subscribe\",\"ticker\":\"BKAF\"}"));
        assertThat(inbox.poll(5, TimeUnit.SECONDS)).contains("\"type\":\"subscribed\"");
        assertThat(inbox.poll(5, TimeUnit.SECONDS)).contains("\"type\":\"book\"").contains("\"lastPrice\":\"100.00\"");
        session.close();
    }

    @Test
    @DisplayName("acepta los orígenes configurados y rechaza los demás")
    void configuredOrigins() throws Exception {
        connect(new LinkedBlockingQueue<>(), "https://demo.pedrogomez.dev").close();
        assertThatThrownBy(() -> connect(new LinkedBlockingQueue<>(), "https://malo.example"))
                .hasRootCauseInstanceOf(Exception.class);
    }
}
