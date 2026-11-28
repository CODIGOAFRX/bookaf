package dev.pedrogomez.bookaf.adapter.out.memory;

import dev.pedrogomez.bookaf.application.port.out.SequencePort;

import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/** Secuencias en memoria. Como una secuencia de base de datos, no participan en el rollback (puede haber huecos). */
public final class InMemorySequencePort implements SequencePort {

    private final ConcurrentHashMap<String, AtomicLong> sequences = new ConcurrentHashMap<>();

    @Override
    public long next(String sequenceName) {
        Objects.requireNonNull(sequenceName, "sequenceName");
        return sequences.computeIfAbsent(sequenceName, name -> new AtomicLong()).incrementAndGet();
    }
}
