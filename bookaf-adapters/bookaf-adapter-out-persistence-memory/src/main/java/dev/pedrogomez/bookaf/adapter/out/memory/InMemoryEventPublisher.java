package dev.pedrogomez.bookaf.adapter.out.memory;

import dev.pedrogomez.bookaf.application.port.in.EventEnvelope;
import dev.pedrogomez.bookaf.application.port.in.RelayEventsUseCase;
import dev.pedrogomez.bookaf.application.port.out.EventPublisher;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Publicador en memoria: dentro de una transacción acumula los eventos y los entrega a {@link RelayEventsUseCase}
 * solo tras el commit, en orden de publicación; si la transacción falla, se descartan. Fuera de transacción entrega
 * al momento. Un fallo del relay no deshace lo confirmado: se registra y se sigue con el resto.
 */
public final class InMemoryEventPublisher implements EventPublisher, TxResource<List<EventEnvelope>> {

    private static final System.Logger LOG = System.getLogger(InMemoryEventPublisher.class.getName());

    private final InMemoryTransactionRunner tx;
    private final RelayEventsUseCase relay;

    public InMemoryEventPublisher(InMemoryTransactionRunner tx, RelayEventsUseCase relay) {
        this.tx = Objects.requireNonNull(tx, "tx");
        this.relay = Objects.requireNonNull(relay, "relay");
    }

    @Override
    public void publish(EventEnvelope event) {
        Objects.requireNonNull(event, "event");
        List<EventEnvelope> pending = tx.workspace(this);
        if (pending == null) {
            deliver(event);
        } else {
            pending.add(event);
        }
    }

    private void deliver(EventEnvelope event) {
        try {
            relay.relay(event);
        } catch (RuntimeException e) {
            LOG.log(System.Logger.Level.WARNING, "No se pudo entregar el evento " + event.type() + " " + event.id(), e);
        }
    }

    @Override
    public List<EventEnvelope> begin() {
        return new ArrayList<>();
    }

    @Override
    public void commit(List<EventEnvelope> pending) {
        // Nada que aplicar: la entrega va en afterCommit, fuera del cerrojo.
    }

    @Override
    public void afterCommit(List<EventEnvelope> pending) {
        pending.forEach(this::deliver);
    }
}
