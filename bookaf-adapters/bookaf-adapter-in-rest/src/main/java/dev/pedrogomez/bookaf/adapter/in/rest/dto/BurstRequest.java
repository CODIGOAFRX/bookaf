package dev.pedrogomez.bookaf.adapter.in.rest.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record BurstRequest(@NotBlank(message = "El ticker es obligatorio") String ticker,
                           @NotNull(message = "El número de órdenes es obligatorio") Integer count) {
}
