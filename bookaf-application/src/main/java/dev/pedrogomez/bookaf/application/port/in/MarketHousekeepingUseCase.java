package dev.pedrogomez.bookaf.application.port.in;

/**
 * Mantenimiento periódico del mercado: detecta las reanudaciones al vencer el cooldown del breaker y las publica
 * ({@code market.resumed} + {@code book.changed}) sin esperar a que llegue una orden nueva.
 */
public interface MarketHousekeepingUseCase {

    void tick();
}
