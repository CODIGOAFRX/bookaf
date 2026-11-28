package dev.pedrogomez.bookaf.adapter.out.jpa;

import dev.pedrogomez.bookaf.application.port.out.TransactionRunner;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * {@link TransactionRunner} sobre el {@code JpaTransactionManager}: todo o nada. Las llamadas anidadas se unen a la
 * transacción externa ({@code PROPAGATION_REQUIRED}). {@link TransactionTemplate} relanza la
 * {@link RuntimeException} o el {@link Error} originales, sin envolver.
 *
 * <p>La caché de libros de {@link JpaOrderBookRepository} se mantiene coherente con esta transacción: sus cambios
 * viven en un staging ligado a ella y solo se publican en {@code afterCommit}; en rollback se descartan.
 */
public final class SpringTransactionRunner implements TransactionRunner {

    private final TransactionTemplate template;

    public SpringTransactionRunner(PlatformTransactionManager transactionManager) {
        this.template = new TransactionTemplate(Objects.requireNonNull(transactionManager, "transactionManager"));
    }

    @Override
    public <T> T inTransaction(Supplier<T> work) {
        Objects.requireNonNull(work, "work");
        return template.execute(status -> work.get());
    }
}
