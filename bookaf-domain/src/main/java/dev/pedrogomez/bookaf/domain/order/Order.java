package dev.pedrogomez.bookaf.domain.order;

import dev.pedrogomez.bookaf.domain.shared.AccountId;
import dev.pedrogomez.bookaf.domain.shared.OrderId;
import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Quantity;
import dev.pedrogomez.bookaf.domain.shared.Ticker;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Orden de compra o venta. Entidad mutable: solo cambia por {@link #fill}, {@link #cancel} y {@link #reject}.
 * Invariante: {@code filled + remaining == original}.
 */
public final class Order {

    private final OrderId id;
    private final AccountId accountId;
    private final Ticker ticker;
    private final Side side;
    private final OrderType type;
    private final TimeInForce tif;
    private final Price limitPrice;
    private final Price protectionPrice;
    private final Quantity original;
    private final long sequence;
    private final Instant acceptedAt;
    private Quantity filled;
    private OrderStatus status;
    private CancelReason cancelReason;

    private Order(OrderId id, AccountId accountId, Ticker ticker, Side side, OrderType type, TimeInForce tif,
                  Price limitPrice, Price protectionPrice, Quantity original, Quantity filled, OrderStatus status,
                  CancelReason cancelReason, long sequence, Instant acceptedAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.accountId = Objects.requireNonNull(accountId, "accountId");
        this.ticker = Objects.requireNonNull(ticker, "ticker");
        this.side = Objects.requireNonNull(side, "side");
        this.type = Objects.requireNonNull(type, "type");
        this.tif = Objects.requireNonNull(tif, "tif");
        this.original = Objects.requireNonNull(original, "original");
        this.filled = Objects.requireNonNull(filled, "filled");
        this.status = Objects.requireNonNull(status, "status");
        this.acceptedAt = Objects.requireNonNull(acceptedAt, "acceptedAt");
        this.limitPrice = limitPrice;
        this.protectionPrice = protectionPrice;
        this.cancelReason = cancelReason;
        this.sequence = sequence;
        if (type == OrderType.LIMIT && limitPrice == null) {
            throw new InvalidOrderException("Una orden LIMIT exige precio límite");
        }
        if (type == OrderType.MARKET && limitPrice != null) {
            throw new InvalidOrderException("Una orden MARKET no admite precio límite");
        }
        if (type == OrderType.LIMIT && protectionPrice != null) {
            throw new InvalidOrderException("Solo una orden MARKET lleva precio de protección");
        }
        if (type == OrderType.MARKET && tif == TimeInForce.GTC) {
            throw new InvalidOrderException("Una orden MARKET no puede ser GTC");
        }
        if (!original.isPositive()) {
            throw new InvalidOrderException("La cantidad de la orden debe ser mayor que cero");
        }
        if (filled.compareTo(original) > 0) {
            throw new InvalidOrderException("La cantidad ejecutada supera la original");
        }
        if ((status == OrderStatus.CANCELLED) != (cancelReason != null)) {
            throw new InvalidOrderException("Solo una orden cancelada lleva motivo de cancelación");
        }
    }

    public static Order limit(OrderId id, AccountId accountId, Ticker ticker, Side side, Price limitPrice,
                              Quantity quantity, TimeInForce tif, long sequence, Instant acceptedAt) {
        Objects.requireNonNull(limitPrice, "limitPrice");
        return new Order(id, accountId, ticker, side, OrderType.LIMIT, tif, limitPrice, null, quantity,
                Quantity.zero(), OrderStatus.NEW, null, sequence, acceptedAt);
    }

    /** MARKET con IOC implícito. */
    public static Order market(OrderId id, AccountId accountId, Ticker ticker, Side side, Quantity quantity,
                               long sequence, Instant acceptedAt) {
        return market(id, accountId, ticker, side, quantity, TimeInForce.IOC, sequence, acceptedAt);
    }

    /** MARKET con IOC o FOK (GTC se rechaza) y sin precio de protección: casa a cualquier precio. */
    public static Order market(OrderId id, AccountId accountId, Ticker ticker, Side side, Quantity quantity,
                               TimeInForce tif, long sequence, Instant acceptedAt) {
        return market(id, accountId, ticker, side, quantity, tif, Optional.empty(), sequence, acceptedAt);
    }

    /**
     * MARKET con precio de protección: una BUY no casa por encima de {@code protectionPrice} y una SELL no casa
     * por debajo. Es la vía que usa la aplicación (ref·(1±collar)); vacío = sin protección.
     */
    public static Order market(OrderId id, AccountId accountId, Ticker ticker, Side side, Quantity quantity,
                               TimeInForce tif, Optional<Price> protectionPrice, long sequence, Instant acceptedAt) {
        return new Order(id, accountId, ticker, side, OrderType.MARKET, tif, null, protectionPrice.orElse(null),
                quantity, Quantity.zero(), OrderStatus.NEW, null, sequence, acceptedAt);
    }

    /** Reconstruye una orden con su estado completo (persistencia). Valida las mismas invariantes. */
    public static Order rehydrate(OrderId id, AccountId accountId, Ticker ticker, Side side, OrderType type,
                                  TimeInForce tif, Optional<Price> limitPrice, Quantity original, Quantity filled,
                                  OrderStatus status, Optional<CancelReason> cancelReason, long sequence,
                                  Instant acceptedAt) {
        return rehydrate(id, accountId, ticker, side, type, tif, limitPrice, Optional.empty(), original, filled,
                status, cancelReason, sequence, acceptedAt);
    }

    /** Como {@link #rehydrate(OrderId, AccountId, Ticker, Side, OrderType, TimeInForce, Optional, Quantity, Quantity, OrderStatus, Optional, long, Instant)} con precio de protección (solo MARKET). */
    public static Order rehydrate(OrderId id, AccountId accountId, Ticker ticker, Side side, OrderType type,
                                  TimeInForce tif, Optional<Price> limitPrice, Optional<Price> protectionPrice,
                                  Quantity original, Quantity filled, OrderStatus status,
                                  Optional<CancelReason> cancelReason, long sequence, Instant acceptedAt) {
        return new Order(id, accountId, ticker, side, type, tif, limitPrice.orElse(null), protectionPrice.orElse(null),
                original, filled, status, cancelReason.orElse(null), sequence, acceptedAt);
    }

    public Order copy() {
        return new Order(id, accountId, ticker, side, type, tif, limitPrice, protectionPrice, original, filled, status,
                cancelReason, sequence, acceptedAt);
    }

    /** Ejecuta {@code quantity} títulos; pasa a PARTIALLY_FILLED o FILLED. */
    public void fill(Quantity quantity) {
        Objects.requireNonNull(quantity, "quantity");
        requireActive("ejecutar");
        if (!quantity.isPositive() || quantity.compareTo(remaining()) > 0) {
            throw new InvalidOrderException("Ejecución de " + quantity + " no válida para la orden " + id
                    + " (pendiente " + remaining() + ")");
        }
        filled = filled.plus(quantity);
        status = remaining().isZero() ? OrderStatus.FILLED : OrderStatus.PARTIALLY_FILLED;
    }

    public void cancel(CancelReason reason) {
        Objects.requireNonNull(reason, "reason");
        requireActive("cancelar");
        status = OrderStatus.CANCELLED;
        cancelReason = reason;
    }

    /** Rechazo por riesgo: solo posible antes de entrar en el libro. */
    public void reject() {
        if (status != OrderStatus.NEW || filled.isPositive()) {
            throw new InvalidOrderException("Solo se puede rechazar una orden nueva sin ejecuciones: " + id);
        }
        status = OrderStatus.REJECTED;
    }

    /**
     * ¿Acepta ejecutar al precio {@code price}? Una LIMIT respeta su límite; una MARKET, su precio de protección
     * si lo tiene (sin protección acepta cualquiera).
     */
    public boolean acceptsPrice(Price price) {
        Price bound = limitPrice != null ? limitPrice : protectionPrice;
        if (bound == null) {
            return true;
        }
        return side == Side.BUY ? bound.compareTo(price) >= 0 : bound.compareTo(price) <= 0;
    }

    /** ¿Lo que impide casar a {@code price} es el precio de protección de una MARKET? */
    public boolean blockedByProtection(Price price) {
        return type == OrderType.MARKET && protectionPrice != null && !acceptsPrice(price);
    }

    private void requireActive(String action) {
        if (!isActive()) {
            throw new InvalidOrderException("No se puede " + action + " la orden " + id + " en estado " + status);
        }
    }

    public boolean isActive() {
        return status.isActive();
    }

    public Quantity remaining() {
        return original.minus(filled);
    }

    public OrderId id() { return id; }
    public AccountId accountId() { return accountId; }
    public Ticker ticker() { return ticker; }
    public Side side() { return side; }
    public OrderType type() { return type; }
    public TimeInForce tif() { return tif; }
    public Optional<Price> limitPrice() { return Optional.ofNullable(limitPrice); }
    public Optional<Price> protectionPrice() { return Optional.ofNullable(protectionPrice); }
    public Quantity original() { return original; }
    public Quantity filled() { return filled; }
    public OrderStatus status() { return status; }
    public Optional<CancelReason> cancelReason() { return Optional.ofNullable(cancelReason); }
    public long sequence() { return sequence; }
    public Instant acceptedAt() { return acceptedAt; }

    @Override
    public String toString() {
        return "Order[" + id + " " + accountId + " " + side + " " + type + "/" + tif + " " + ticker
                + (limitPrice != null ? " @" + limitPrice : "") + (protectionPrice != null ? " prot " + protectionPrice : "")
                + " " + filled + "/" + original + " " + status
                + (cancelReason != null ? "(" + cancelReason + ")" : "") + "]";
    }
}
