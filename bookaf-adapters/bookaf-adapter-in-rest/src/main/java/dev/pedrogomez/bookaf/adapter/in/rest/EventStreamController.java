package dev.pedrogomez.bookaf.adapter.in.rest;

import dev.pedrogomez.bookaf.application.port.in.EventEnvelope;
import dev.pedrogomez.bookaf.application.port.in.StreamEventsUseCase;
import dev.pedrogomez.bookaf.application.port.in.Subscription;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * {@code GET /api/events/stream}: Server-Sent Events con todos los eventos confirmados. Cada evento lleva
 * {@code id} = id del sobre y {@code event} = tipo ({@code trade.executed}, {@code book.changed}…); los datos son el
 * sobre en JSON. Comentario de latido cada 15 s.
 *
 * <p>El suscriptor solo encola (nunca bloquea al escritor del motor); un hilo virtual por conexión vacía la cola hacia
 * el cliente. Si un cliente lento llena la cola, se cierra su conexión y el navegador reconecta.
 */
@RestController
public class EventStreamController {

    static final Duration HEARTBEAT = Duration.ofSeconds(15);
    static final Duration EMITTER_TIMEOUT = Duration.ofMinutes(30);
    static final int QUEUE_CAPACITY = 4_096;
    private static final long RECONNECT_MILLIS = 3_000;
    private static final AtomicLong CONNECTIONS = new AtomicLong();

    private final StreamEventsUseCase events;

    public EventStreamController(StreamEventsUseCase events) {
        this.events = events;
    }

    @GetMapping(path = "/api/events/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream() {
        SseEmitter emitter = new SseEmitter(EMITTER_TIMEOUT.toMillis());
        BlockingQueue<EventEnvelope> queue = new ArrayBlockingQueue<>(QUEUE_CAPACITY);
        AtomicBoolean open = new AtomicBoolean(true);
        Subscription subscription = events.subscribe(event -> {
            if (open.get() && !queue.offer(event)) {
                open.set(false); // cliente demasiado lento: se cierra y reconectará
            }
        });
        Thread sender = Thread.ofVirtual()
                .name("bookaf-sse-" + CONNECTIONS.incrementAndGet())
                .unstarted(() -> pump(emitter, queue, open, subscription));
        Runnable shutdown = () -> {
            open.set(false);
            subscription.close();
            sender.interrupt();
        };
        emitter.onCompletion(shutdown);
        emitter.onTimeout(shutdown);
        emitter.onError(error -> shutdown.run());
        sender.start();
        return emitter;
    }

    private static void pump(SseEmitter emitter, BlockingQueue<EventEnvelope> queue, AtomicBoolean open,
                             Subscription subscription) {
        try {
            emitter.send(SseEmitter.event().reconnectTime(RECONNECT_MILLIS).comment("conectado"));
            while (open.get()) {
                EventEnvelope event = queue.poll(HEARTBEAT.toMillis(), TimeUnit.MILLISECONDS);
                if (event == null) {
                    emitter.send(SseEmitter.event().comment("latido"));
                } else {
                    emitter.send(SseEmitter.event().id(event.id()).name(event.type())
                            .data(toJson(event), MediaType.APPLICATION_JSON));
                }
            }
            emitter.complete();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException | IllegalStateException e) {
            // El cliente se ha ido o el emisor ya estaba cerrado.
            emitter.completeWithError(e);
        } finally {
            open.set(false);
            subscription.close();
        }
    }

    static Map<String, Object> toJson(EventEnvelope event) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("id", event.id());
        json.put("type", event.type());
        json.put("occurredAt", event.occurredAt().toString());
        json.put("payload", event.payload());
        return json;
    }
}
