package dev.pedrogomez.bookaf.application.port.out;

import java.time.Instant;

public interface ClockPort {

    Instant now();
}
