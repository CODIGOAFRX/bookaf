package dev.pedrogomez.bookaf.application.port.in;

public interface SubmitOrderUseCase {

    /**
     * @throws OrderRejectedException       si el riesgo pre-trade la rechaza (el rechazo queda registrado y publicado)
     * @throws IdempotencyConflictException si la clave ya se usó con otro contenido
     * @throws dev.pedrogomez.bookaf.domain.book.MarketHaltedException si el ticker está detenido
     * @throws AccountNotFoundException     si la cuenta no existe
     * @throws dev.pedrogomez.bookaf.domain.book.UnknownTickerException si el ticker no cotiza
     */
    SubmitOrderResult submit(SubmitOrderCommand command);
}
