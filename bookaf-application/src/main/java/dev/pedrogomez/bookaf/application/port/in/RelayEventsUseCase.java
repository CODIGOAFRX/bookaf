package dev.pedrogomez.bookaf.application.port.in;

/** Entrada de eventos ya confirmados (outbox, publisher en memoria tras commit o telemetría). */
public interface RelayEventsUseCase {

    void relay(EventEnvelope event);
}
