package dev.pedrogomez.bookaf.domain.order;

import dev.pedrogomez.bookaf.domain.shared.DomainException;

/** La orden no es coherente (precio en una MARKET, MARKET+GTC, transición de estado imposible...). */
public class InvalidOrderException extends DomainException {

    public static final String CODE = "INVALID_ORDER";

    public InvalidOrderException(String message) {
        super(CODE, message);
    }
}
