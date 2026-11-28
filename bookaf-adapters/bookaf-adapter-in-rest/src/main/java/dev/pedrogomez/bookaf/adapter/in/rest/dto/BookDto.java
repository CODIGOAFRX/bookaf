package dev.pedrogomez.bookaf.adapter.in.rest.dto;

import java.util.List;

/** Foto del libro: bids y asks de mejor a peor. */
public record BookDto(String ticker, List<LevelDto> bids, List<LevelDto> asks, String lastPrice, String spread,
                      String status, String haltedUntil) {
}
