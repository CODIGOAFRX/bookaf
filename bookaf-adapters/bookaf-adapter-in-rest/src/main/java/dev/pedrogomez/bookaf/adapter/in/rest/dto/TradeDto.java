package dev.pedrogomez.bookaf.adapter.in.rest.dto;

/** Ejecución; precio y nocional como string decimal. */
public record TradeDto(String id, String ticker, String price, long quantity, String notional, String buyOrderId,
                       String sellOrderId, String buyAccount, String sellAccount, String aggressor, String executedAt,
                       long sequence) {
}
