package dev.pedrogomez.bookaf.application.fakes;

import dev.pedrogomez.bookaf.application.port.in.EventEnvelope;
import dev.pedrogomez.bookaf.application.port.in.RelayEventsUseCase;
import dev.pedrogomez.bookaf.application.port.out.EventPublisher;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Acumula los eventos de la transacción y solo los entrega (y reenvía al relay, si hay) tras el commit. */
public final class FakeEventPublisher implements EventPublisher, TxParticipant {

    private final Optional<RelayEventsUseCase> relay;
    private List<EventEnvelope> pending = new ArrayList<>();
    private final List<EventEnvelope> delivered = new ArrayList<>();

    public FakeEventPublisher() {
        this(null);
    }

    public FakeEventPublisher(RelayEventsUseCase relay) {
        this.relay = Optional.ofNullable(relay);
    }

    @Override
    public void publish(EventEnvelope event) {
        pending.add(event);
    }

    public List<EventEnvelope> delivered() {
        return List.copyOf(delivered);
    }

    public List<String> deliveredTypes() {
        return delivered.stream().map(EventEnvelope::type).toList();
    }

    public void clear() {
        delivered.clear();
    }

    @Override
    public Object snapshot() {
        return new ArrayList<>(pending);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void restore(Object snapshot) {
        pending = (List<EventEnvelope>) snapshot;
    }

    @Override
    public void afterCommit() {
        List<EventEnvelope> committed = pending;
        pending = new ArrayList<>();
        delivered.addAll(committed);
        relay.ifPresent(r -> committed.forEach(r::relay));
    }
}
