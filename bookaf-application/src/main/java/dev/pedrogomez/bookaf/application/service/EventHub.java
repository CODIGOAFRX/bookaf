package dev.pedrogomez.bookaf.application.service;

import dev.pedrogomez.bookaf.application.port.in.EventEnvelope;
import dev.pedrogomez.bookaf.application.port.in.RelayEventsUseCase;
import dev.pedrogomez.bookaf.application.port.in.StreamEventsUseCase;
import dev.pedrogomez.bookaf.application.port.in.Subscription;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/** Reparte los eventos confirmados a los suscriptores. Un suscriptor que lanza queda dado de baja. */
public final class EventHub implements StreamEventsUseCase, RelayEventsUseCase {

    private final List<HubSubscription> subscribers = new CopyOnWriteArrayList<>();

    @Override
    public Subscription subscribe(Consumer<EventEnvelope> subscriber) {
        HubSubscription subscription = new HubSubscription(Objects.requireNonNull(subscriber, "subscriber"));
        subscribers.add(subscription);
        return subscription;
    }

    @Override
    public void relay(EventEnvelope event) {
        Objects.requireNonNull(event, "event");
        for (HubSubscription subscription : subscribers) {
            try {
                subscription.consumer.accept(event);
            } catch (RuntimeException e) {
                subscription.close();
            }
        }
    }

    public int subscriberCount() {
        return subscribers.size();
    }

    private final class HubSubscription implements Subscription {

        private final Consumer<EventEnvelope> consumer;

        private HubSubscription(Consumer<EventEnvelope> consumer) {
            this.consumer = consumer;
        }

        @Override
        public boolean isActive() {
            return subscribers.contains(this);
        }

        @Override
        public void close() {
            subscribers.remove(this);
        }
    }
}
