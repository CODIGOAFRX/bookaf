package dev.pedrogomez.bookaf.domain.order;

public enum OrderStatus {
    NEW,
    PARTIALLY_FILLED,
    FILLED,
    CANCELLED,
    REJECTED;

    public boolean isActive() {
        return this == NEW || this == PARTIALLY_FILLED;
    }
}
