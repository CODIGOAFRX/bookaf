package dev.pedrogomez.bookaf.adapter.in.rest.dto;

/** Orden; precios como string decimal. */
public record OrderDto(String id, String accountId, String ticker, String side, String type, String tif,
                       String limitPrice, long quantity, long filled, long remaining, String status,
                       String cancelReason, long sequence, String acceptedAt) {
}
