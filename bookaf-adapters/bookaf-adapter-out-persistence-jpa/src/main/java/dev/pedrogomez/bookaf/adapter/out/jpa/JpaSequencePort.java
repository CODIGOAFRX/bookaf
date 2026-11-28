package dev.pedrogomez.bookaf.adapter.out.jpa;

import dev.pedrogomez.bookaf.application.port.out.SequencePort;
import jakarta.persistence.EntityManager;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.Objects;

/**
 * Secuencias con nombre en la tabla {@code sequences}. Un {@code INSERT ... ON CONFLICT DO UPDATE ... RETURNING}
 * crea la fila con 1 o la incrementa de forma atómica (bloquea la fila hasta el fin de la transacción). Al ser
 * transaccional, un rollback devuelve la secuencia a su valor anterior y no deja huecos.
 */
public final class JpaSequencePort implements SequencePort {

    private static final String NEXT = """
            INSERT INTO sequences (name, value) VALUES (:name, 1)
            ON CONFLICT (name) DO UPDATE SET value = sequences.value + 1
            RETURNING value""";

    private final JpaSupport jpa;

    public JpaSequencePort(EntityManager em, PlatformTransactionManager transactionManager) {
        this.jpa = new JpaSupport(em, transactionManager);
    }

    @Override
    public long next(String sequenceName) {
        Objects.requireNonNull(sequenceName, "sequenceName");
        if (sequenceName.isBlank()) {
            throw new IllegalArgumentException("El nombre de la secuencia no puede estar vacío");
        }
        return jpa.inTx(() -> ((Number) jpa.em().createNativeQuery(NEXT, Long.class)
                .setParameter("name", sequenceName)
                .getSingleResult()).longValue());
    }
}
