package dev.pedrogomez.bookaf.adapter.in.rest.dto;

import jakarta.validation.constraints.NotNull;

public record MarketMakersDto(@NotNull(message = "Indica enabled: true o false") Boolean enabled) {
}
