package dev.pedrogomez.bookaf.application.port.in;

/**
 * @param rejected rechazadas por riesgo, por mercado detenido o por ser inválidas
 * @param halts    halts disparados durante el replay
 */
public record ReplaySummary(int submitted, int accepted, int rejected, int trades, int halts) {
}
