package dev.pedrogomez.bookaf.application.fakes;

import dev.pedrogomez.bookaf.application.port.out.SequencePort;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/** Como una secuencia de base de datos: no participa en el rollback (puede dejar huecos). */
public final class FakeSequencePort implements SequencePort {

    private final Map<String, AtomicLong> sequences = new ConcurrentHashMap<>();

    @Override
    public long next(String sequenceName) {
        return sequences.computeIfAbsent(sequenceName, name -> new AtomicLong()).incrementAndGet();
    }
}
