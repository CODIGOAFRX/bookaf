package dev.pedrogomez.bookaf.bootstrap;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

/** Cliente HTTP mínimo para los tests de arranque: JSON y un grabador del stream SSE. */
final class ApiClient implements AutoCloseable {

    record Response(int status, Map<String, Object> body, HttpResponse<String> raw) {
    }

    record SseEvent(String type, Map<String, Object> envelope) {
        @SuppressWarnings("unchecked")
        Map<String, Object> payload() {
            return (Map<String, Object>) envelope.get("payload");
        }
    }

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {
    };

    private final String base;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final List<SseEvent> events = new CopyOnWriteArrayList<>();
    private CompletableFuture<?> stream;

    ApiClient(int port) {
        this.base = "http://localhost:" + port;
    }

    Response post(String path, String json, String... headers) throws IOException, InterruptedException {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(base + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json));
        for (int i = 0; i < headers.length; i += 2) {
            request.header(headers[i], headers[i + 1]);
        }
        return send(request.build());
    }

    Response get(String path) throws IOException, InterruptedException {
        return send(HttpRequest.newBuilder(URI.create(base + path)).GET().build());
    }

    private Response send(HttpRequest request) throws IOException, InterruptedException {
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        String body = response.body();
        Map<String, Object> parsed = body == null || body.isBlank() || !body.trim().startsWith("{")
                ? Map.of() : JSON.readValue(body, MAP);
        return new Response(response.statusCode(), parsed, response);
    }

    /** Se suscribe a {@code /api/events/stream} y va guardando los eventos. */
    void recordEvents() {
        HttpRequest request = HttpRequest.newBuilder(URI.create(base + "/api/events/stream"))
                .header("Accept", "text/event-stream").GET().build();
        String[] type = new String[1];
        stream = http.sendAsync(request, HttpResponse.BodyHandlers.ofLines()).thenAccept(response ->
                response.body().forEach(line -> {
                    if (line.startsWith("event:")) {
                        type[0] = line.substring(6).trim();
                    } else if (line.startsWith("data:") && type[0] != null) {
                        events.add(new SseEvent(type[0], JSON.readValue(line.substring(5).trim(), MAP)));
                        type[0] = null;
                    }
                }));
    }

    List<SseEvent> events() {
        return List.copyOf(events);
    }

    /** Espera hasta que algún evento cumpla la condición (o se agota el tiempo). */
    boolean await(Predicate<SseEvent> condition, Duration timeout) throws InterruptedException {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (System.nanoTime() < deadline) {
            if (events.stream().anyMatch(condition)) {
                return true;
            }
            Thread.sleep(50);
        }
        return false;
    }

    @Override
    public void close() {
        if (stream != null) {
            stream.cancel(true);
        }
        http.close();
    }
}
