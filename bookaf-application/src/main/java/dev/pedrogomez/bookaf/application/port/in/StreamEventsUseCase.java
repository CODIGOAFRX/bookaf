package dev.pedrogomez.bookaf.application.port.in;

import java.util.function.Consumer;

public interface StreamEventsUseCase {

    /** Un suscriptor que lanza una excepción queda dado de baja. */
    Subscription subscribe(Consumer<EventEnvelope> subscriber);
}
