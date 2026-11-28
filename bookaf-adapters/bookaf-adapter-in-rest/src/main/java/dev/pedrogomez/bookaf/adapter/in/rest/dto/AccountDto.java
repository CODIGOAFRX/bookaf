package dev.pedrogomez.bookaf.adapter.in.rest.dto;

import java.util.Map;

public record AccountDto(String id, String displayName, String cash, String availableCash, String openExposure,
                         String maxExposure, Map<String, Long> positions, Map<String, Long> availableShares,
                         int openReservations, boolean marketMaker) {
}
