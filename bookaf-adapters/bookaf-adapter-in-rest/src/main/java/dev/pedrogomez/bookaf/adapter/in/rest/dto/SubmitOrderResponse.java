package dev.pedrogomez.bookaf.adapter.in.rest.dto;

import java.util.List;

public record SubmitOrderResponse(OrderDto order, List<TradeDto> trades, boolean replayed, boolean haltTriggered) {
}
