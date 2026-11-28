package dev.pedrogomez.bookaf.adapter.in.rest.dto;

import java.util.List;

public record JournalEntryDto(String id, long sequence, String postedAt, String kind, String description,
                              String tradeId, List<PostingDto> postings, String previousHash, String hash) {
}
