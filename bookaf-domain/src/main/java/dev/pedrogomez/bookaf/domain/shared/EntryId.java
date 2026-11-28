package dev.pedrogomez.bookaf.domain.shared;

import java.util.Objects;

public record EntryId(String value) {

    public EntryId {
        Objects.requireNonNull(value, "value");
        if (value.isBlank()) {
            throw new IllegalArgumentException("El id de asiento no puede estar vacío");
        }
    }

    public static EntryId of(String value) {
        return new EntryId(value);
    }

    public static EntryId next(long seq) {
        return new EntryId("J-" + seq);
    }

    @Override
    public String toString() {
        return value;
    }
}
