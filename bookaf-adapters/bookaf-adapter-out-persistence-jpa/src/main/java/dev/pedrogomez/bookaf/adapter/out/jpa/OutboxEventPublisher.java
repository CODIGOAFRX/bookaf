package dev.pedrogomez.bookaf.adapter.out.jpa;

import dev.pedrogomez.bookaf.adapter.out.jpa.entity.OutboxEntity;
import dev.pedrogomez.bookaf.application.port.in.EventEnvelope;
import dev.pedrogomez.bookaf.application.port.out.EventPublisher;
import jakarta.persistence.EntityManager;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.json.JsonMapper;

import java.util.Objects;

/**
 * Outbox transaccional: cada evento se inserta en {@code outbox} dentro de la transacción de negocio, así que solo
 * existe si esta se confirma. El relay de {@code bookaf-adapter-out-outbox} lo entrega después a
 * {@code RelayEventsUseCase} y rellena {@code published_at}.
 *
 * <p>Contrato de la fila: {@code event_id} = {@link EventEnvelope#id()}, {@code type}, {@code occurred_at}
 * ({@code timestamptz}, precisión de microsegundos) y {@code payload} = el mapa serializado como objeto JSON.
 */
public final class OutboxEventPublisher implements EventPublisher {

    private final JpaSupport jpa;
    private final JsonMapper mapper;

    public OutboxEventPublisher(EntityManager em, PlatformTransactionManager transactionManager, JsonMapper mapper) {
        this.jpa = new JpaSupport(em, transactionManager);
        this.mapper = Objects.requireNonNull(mapper, "mapper");
    }

    @Override
    public void publish(EventEnvelope event) {
        Objects.requireNonNull(event, "event");
        String payload = mapper.writeValueAsString(event.payload());
        jpa.inTx(() -> jpa.em().persist(new OutboxEntity(event.id(), event.type(), event.occurredAt(), payload)));
    }
}
