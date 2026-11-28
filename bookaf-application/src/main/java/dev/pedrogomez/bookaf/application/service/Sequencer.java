package dev.pedrogomez.bookaf.application.service;

import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/**
 * Sequencer global de un único escritor: todas las escrituras de mercado pasan por aquí en orden de llegada
 * (cerrojo justo). Es reentrante, así que un caso de uso puede invocar a otro dentro de su sección crítica.
 */
public final class Sequencer {

    private final ReentrantLock lock = new ReentrantLock(true);

    public <T> T execute(Supplier<T> work) {
        lock.lock();
        try {
            return work.get();
        } finally {
            lock.unlock();
        }
    }

    public void run(Runnable work) {
        execute(() -> {
            work.run();
            return null;
        });
    }

    public boolean isHeldByCurrentThread() {
        return lock.isHeldByCurrentThread();
    }
}
