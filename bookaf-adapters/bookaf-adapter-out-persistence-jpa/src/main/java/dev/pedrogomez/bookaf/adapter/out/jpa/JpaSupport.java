package dev.pedrogomez.bookaf.adapter.out.jpa;

import jakarta.persistence.EntityManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * Lo que comparten los adaptadores JPA: el {@link EntityManager} compartido (ligado a la transacción en curso) y una
 * plantilla {@code PROPAGATION_REQUIRED}. Cada operación de un puerto se une a la transacción de
 * {@link SpringTransactionRunner} si la hay, o abre la suya si se llama fuera (así funcionan también sueltos).
 */
final class JpaSupport {

    private final EntityManager em;
    private final TransactionTemplate tx;

    JpaSupport(EntityManager em, PlatformTransactionManager transactionManager) {
        this.em = Objects.requireNonNull(em, "em");
        this.tx = new TransactionTemplate(Objects.requireNonNull(transactionManager, "transactionManager"));
    }

    EntityManager em() {
        return em;
    }

    <T> T inTx(Supplier<T> work) {
        return tx.execute(status -> work.get());
    }

    void inTx(Runnable work) {
        tx.executeWithoutResult(status -> work.run());
    }

    /**
     * {@code TRUNCATE ... RESTART IDENTITY} de las tablas indicadas. Antes vuelca lo pendiente y después vacía el
     * contexto de persistencia, que quedaría con entidades que ya no existen.
     */
    void truncate(String... tables) {
        inTx(() -> {
            em.flush();
            em.createNativeQuery("TRUNCATE TABLE " + String.join(", ", tables) + " RESTART IDENTITY")
                    .executeUpdate();
            em.clear();
        });
    }
}
