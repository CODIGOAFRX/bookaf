package dev.pedrogomez.bookaf.adapter.out.memory;

import dev.pedrogomez.bookaf.application.port.out.ClockPort;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

/** Reloj del sistema truncado a microsegundos (la precisión de {@code timestamptz} y del hash del diario). */
public final class SystemClock implements ClockPort {

    private final Clock clock;

    public SystemClock() {
        this(Clock.systemUTC());
    }

    public SystemClock(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
