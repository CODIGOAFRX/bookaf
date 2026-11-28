package dev.pedrogomez.bookaf.application.port.out;

import dev.pedrogomez.bookaf.application.port.in.EventEnvelope;

public interface EventPublisher {

    /** Se llama dentro de la transacción; la implementación entrega el evento solo tras el commit. */
    void publish(EventEnvelope event);
}
