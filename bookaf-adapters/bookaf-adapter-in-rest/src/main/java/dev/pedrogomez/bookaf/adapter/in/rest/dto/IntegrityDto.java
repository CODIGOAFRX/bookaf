package dev.pedrogomez.bookaf.adapter.in.rest.dto;

import java.util.Map;

public record IntegrityDto(boolean ok, boolean balanced, boolean chainIntact, Map<String, String> totalDebits,
                           Map<String, String> totalCredits, long entries, Long firstBrokenSequence) {
}
