package dev.pedrogomez.bookaf.adapter.in.rest.dto;

public record ChaosOutcomeDto(String action, String ticker, int ordersSubmitted, int ordersRejected, int trades,
                              boolean haltTriggered, String lastPrice, String targetPrice,
                              String haltedUntil, String detail) {
}
