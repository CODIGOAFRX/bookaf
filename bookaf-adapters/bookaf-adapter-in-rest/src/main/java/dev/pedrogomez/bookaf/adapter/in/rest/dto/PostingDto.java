package dev.pedrogomez.bookaf.adapter.in.rest.dto;

/** Apunte: {@code account} en forma canónica {@code OWNER:KIND:ASSET}. */
public record PostingDto(String account, String owner, String kind, String asset, String direction, String amount) {
}
