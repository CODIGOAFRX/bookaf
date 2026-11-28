package dev.pedrogomez.bookaf.adapter.in.rest;

import dev.pedrogomez.bookaf.adapter.in.rest.dto.OrderDto;
import dev.pedrogomez.bookaf.adapter.in.rest.dto.SubmitOrderRequest;
import dev.pedrogomez.bookaf.adapter.in.rest.dto.SubmitOrderResponse;
import dev.pedrogomez.bookaf.application.port.in.CancelOrderUseCase;
import dev.pedrogomez.bookaf.application.port.in.GetOrderBookUseCase;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderResult;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderUseCase;
import dev.pedrogomez.bookaf.domain.order.OrderNotFoundException;
import dev.pedrogomez.bookaf.domain.shared.AccountId;
import dev.pedrogomez.bookaf.domain.shared.OrderId;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.Optional;

/** Alta, consulta y cancelación de órdenes. */
@RestController
@RequestMapping("/api/orders")
public class OrderController {

    public static final String IDEMPOTENCY_KEY = "Idempotency-Key";
    public static final String IDEMPOTENT_REPLAYED = "Idempotent-Replayed";

    private final SubmitOrderUseCase submit;
    private final CancelOrderUseCase cancel;
    private final GetOrderBookUseCase queries;

    public OrderController(SubmitOrderUseCase submit, CancelOrderUseCase cancel, GetOrderBookUseCase queries) {
        this.submit = submit;
        this.cancel = cancel;
        this.queries = queries;
    }

    /** 201 si la orden es nueva; 200 con {@code Idempotent-Replayed: true} si repite una {@code Idempotency-Key}. */
    @PostMapping
    public ResponseEntity<SubmitOrderResponse> submit(
            @RequestHeader(name = IDEMPOTENCY_KEY, required = false) String idempotencyKey,
            @Valid @RequestBody SubmitOrderRequest request) {
        SubmitOrderResult result = submit.submit(RestMapper.toCommand(request, Optional.ofNullable(idempotencyKey)));
        SubmitOrderResponse body = RestMapper.toDto(result);
        if (result.replayed()) {
            return ResponseEntity.ok().header(IDEMPOTENT_REPLAYED, "true").body(body);
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .location(URI.create("/api/orders/" + result.order().id().value()))
                .body(body);
    }

    @GetMapping("/{id}")
    public OrderDto order(@PathVariable String id) {
        OrderId orderId = OrderId.of(id);
        return queries.order(orderId).map(RestMapper::toDto).orElseThrow(() -> new OrderNotFoundException(orderId));
    }

    @DeleteMapping("/{id}")
    public OrderDto cancel(@PathVariable String id, @RequestParam String accountId) {
        return RestMapper.toDto(cancel.cancel(AccountId.of(accountId.trim()), OrderId.of(id)));
    }
}
