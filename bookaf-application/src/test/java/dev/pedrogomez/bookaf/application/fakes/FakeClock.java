package dev.pedrogomez.bookaf.application.fakes;

import dev.pedrogomez.bookaf.application.port.out.ClockPort;

import java.time.Duration;
import java.time.Instant;

/** Reloj manual (milisegundos exactos para que los instantes sobrevivan a cualquier persistencia). */
public final class FakeClock implements ClockPort {

    private Instant now;

    public FakeClock() {
        this(Instant.parse("2026-11-28T09:00:00Z"));
    }

    public FakeClock(Instant start) {
        this.now = start;
    }

    @Override
    public Instant now() {
        return now;
    }

    public void advance(Duration duration) {
        now = now.plus(duration);
    }

    public void set(Instant instant) {
        now = instant;
    }
}
