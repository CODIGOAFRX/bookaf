package dev.pedrogomez.bookaf.application.port.in;

import dev.pedrogomez.bookaf.domain.shared.AccountId;
import dev.pedrogomez.bookaf.domain.shared.OrderId;

public interface CancelOrderUseCase {

    /**
     * Cancela una orden en reposo y libera su reserva.
     *
     * @throws dev.pedrogomez.bookaf.domain.order.OrderNotFoundException si no está en ningún libro
     * @throws NotOrderOwnerException si la orden es de otra cuenta
     */
    OrderView cancel(AccountId accountId, OrderId orderId);
}
