package dev.pedrogomez.bookaf.adapter.in.rest.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Alta de orden. {@code type}: {@code LIMIT} o {@code MARKET}; también se aceptan los atajos de la UI {@code IOC} y
 * {@code FOK} (= LIMIT con ese TIF). {@code tif} es opcional: GTC para LIMIT e IOC para MARKET. {@code price} es un
 * string decimal con tick 0,01 y solo se admite en LIMIT.
 */
public record SubmitOrderRequest(
        @NotBlank(message = "La cuenta es obligatoria") String accountId,
        @NotBlank(message = "El ticker es obligatorio") String ticker,
        @NotBlank(message = "El lado es obligatorio (BUY o SELL)") String side,
        @NotBlank(message = "El tipo es obligatorio (LIMIT, MARKET, IOC o FOK)") String type,
        String tif,
        @NotNull(message = "La cantidad es obligatoria") @Positive(message = "La cantidad debe ser mayor que cero") Long quantity,
        String price) {
}
