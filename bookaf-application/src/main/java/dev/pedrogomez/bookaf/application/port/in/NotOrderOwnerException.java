package dev.pedrogomez.bookaf.application.port.in;

import dev.pedrogomez.bookaf.domain.shared.AccountId;
import dev.pedrogomez.bookaf.domain.shared.DomainException;
import dev.pedrogomez.bookaf.domain.shared.OrderId;

public class NotOrderOwnerException extends DomainException {

    public static final String CODE = "NOT_ORDER_OWNER";

    public NotOrderOwnerException(AccountId accountId, OrderId orderId) {
        super(CODE, "La orden " + orderId + " no pertenece a la cuenta " + accountId);
    }
}
