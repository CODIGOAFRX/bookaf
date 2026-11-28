package dev.pedrogomez.bookaf.adapter.in.rest.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/** {@code percent}: fracción en (0, 1), como string decimal o número ({@code "0.15"} = −15 %). */
public record FlashCrashRequest(@NotBlank(message = "El ticker es obligatorio") String ticker,
                                @NotNull(message = "El porcentaje es obligatorio") BigDecimal percent) {
}
