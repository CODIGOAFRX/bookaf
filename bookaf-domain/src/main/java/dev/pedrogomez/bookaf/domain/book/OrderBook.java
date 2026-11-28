package dev.pedrogomez.bookaf.domain.book;

import dev.pedrogomez.bookaf.domain.breaker.BreakerConfig;
import dev.pedrogomez.bookaf.domain.breaker.MarketStatus;
import dev.pedrogomez.bookaf.domain.breaker.PriceBand;
import dev.pedrogomez.bookaf.domain.breaker.VolatilityCircuitBreaker;
import dev.pedrogomez.bookaf.domain.order.CancelReason;
import dev.pedrogomez.bookaf.domain.order.InvalidOrderException;
import dev.pedrogomez.bookaf.domain.order.Order;
import dev.pedrogomez.bookaf.domain.order.OrderNotFoundException;
import dev.pedrogomez.bookaf.domain.order.OrderStatus;
import dev.pedrogomez.bookaf.domain.order.OrderType;
import dev.pedrogomez.bookaf.domain.order.Side;
import dev.pedrogomez.bookaf.domain.order.TimeInForce;
import dev.pedrogomez.bookaf.domain.shared.Money;
import dev.pedrogomez.bookaf.domain.shared.OrderId;
import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Quantity;
import dev.pedrogomez.bookaf.domain.shared.Ticker;
import dev.pedrogomez.bookaf.domain.shared.TradeId;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.LongSupplier;

/**
 * Libro de órdenes de un ticker con prioridad precio-tiempo (FIFO por nivel).
 * Invariante: tras cualquier {@code submit}, {@code bestBid < bestAsk} o algún lado vacío.
 *
 * <p>Una MARKET con precio de protección no casa más allá de él; su resto se cancela con {@code MARKET_PROTECTION}
 * (o {@code MARKET_NO_LIQUIDITY} si lo que se acaba es el libro). Prevención de auto-cruce: si la agresora iba a
 * casar con una orden en reposo de su misma cuenta, esa orden se cancela con {@code SELF_TRADE_PREVENTION} y el
 * casado sigue con el siguiente maker; en una FOK la liquidez propia no cuenta.
 */
public final class OrderBook {

    /** Órdenes terminadas que se conservan para consulta ({@link #find}). */
    static final int CLOSED_ORDERS_RETAINED = 1_000;

    private final Ticker ticker;
    private final NavigableMap<Price, Deque<Order>> bids = new TreeMap<>(Comparator.reverseOrder());
    private final NavigableMap<Price, Deque<Order>> asks = new TreeMap<>();
    private final Map<OrderId, Order> resting = new HashMap<>();
    private final LinkedHashMap<OrderId, Order> closed = new LinkedHashMap<>(16, 0.75f, false) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<OrderId, Order> eldest) {
            return size() > CLOSED_ORDERS_RETAINED;
        }
    };
    private final VolatilityCircuitBreaker breaker;
    private Price lastPrice;
    private long localTradeSequence;

    public OrderBook(Ticker ticker) {
        this(ticker, BreakerConfig.DEFAULT, Optional.empty());
    }

    public OrderBook(Ticker ticker, BreakerConfig config, Optional<Price> lastPrice) {
        this.ticker = Objects.requireNonNull(ticker, "ticker");
        this.lastPrice = Objects.requireNonNull(lastPrice, "lastPrice").orElse(null);
        this.breaker = new VolatilityCircuitBreaker(config, lastPrice);
    }

    /** Libro vacío con precio de apertura como último precio y referencia del breaker. */
    public static OrderBook opening(Ticker ticker, Price openingPrice) {
        return new OrderBook(ticker, BreakerConfig.DEFAULT, Optional.of(openingPrice));
    }

    public static OrderBook opening(Ticker ticker, Price openingPrice, BreakerConfig config) {
        return new OrderBook(ticker, config, Optional.of(openingPrice));
    }

    private OrderBook(OrderBook source) {
        this.ticker = source.ticker;
        this.breaker = source.breaker.copy();
        this.lastPrice = source.lastPrice;
        this.localTradeSequence = source.localTradeSequence;
        source.openOrders().forEach(order -> place(order.copy()));
        source.closed.values().forEach(order -> closed.put(order.id(), order.copy()));
    }

    /** Copia profunda (órdenes, breaker y archivo de terminadas). Útil para staging transaccional. */
    public OrderBook copy() {
        return new OrderBook(this);
    }

    /** Casa con ids de trade de un contador local del libro (pensado para tests de dominio). */
    public MatchResult submit(Order incoming, Instant now) {
        return submit(incoming, now, () -> ++localTradeSequence);
    }

    /**
     * Casa la orden entrante contra el lado contrario.
     *
     * @param tradeSequence fuente de secuencias globales para los trades ({@code "T-" + seq})
     * @throws MarketHaltedException si el breaker está detenido en {@code now}; en ese caso no hay efectos
     */
    public MatchResult submit(Order incoming, Instant now, LongSupplier tradeSequence) {
        Objects.requireNonNull(incoming, "incoming");
        Objects.requireNonNull(now, "now");
        Objects.requireNonNull(tradeSequence, "tradeSequence");
        if (!incoming.ticker().equals(ticker)) {
            throw new InvalidOrderException("La orden " + incoming.id() + " es de " + incoming.ticker() + ", no de " + ticker);
        }
        if (incoming.status() != OrderStatus.NEW) {
            throw new InvalidOrderException("Solo se admiten órdenes nuevas en el libro: " + incoming.id());
        }
        if (resting.containsKey(incoming.id()) || closed.containsKey(incoming.id())) {
            throw new InvalidOrderException("Orden duplicada: " + incoming.id());
        }
        if (breaker.status(now) == MarketStatus.HALTED) {
            throw new MarketHaltedException(ticker, breaker.haltedUntil());
        }

        if (incoming.tif() == TimeInForce.FOK
                && crossableLiquidity(incoming, breaker.band(now)).compareTo(incoming.remaining()) < 0) {
            incoming.cancel(CancelReason.FOK_INSUFFICIENT_LIQUIDITY);
            archive(incoming);
            return new MatchResult(incoming, List.of(), List.of(), false);
        }

        NavigableMap<Price, Deque<Order>> opposite = sideOf(incoming.side().opposite());
        List<Trade> trades = new ArrayList<>();
        Map<OrderId, Order> touched = new LinkedHashMap<>();
        List<Order> selfTradeCancelled = new ArrayList<>();
        boolean haltTriggered = false;
        boolean protectionReached = false;

        while (incoming.remaining().isPositive() && !opposite.isEmpty()) {
            Map.Entry<Price, Deque<Order>> best = opposite.firstEntry();
            Price makerPrice = best.getKey();
            if (!incoming.acceptsPrice(makerPrice)) {
                protectionReached = incoming.blockedByProtection(makerPrice);
                break;
            }
            if (!breaker.band(now).contains(makerPrice)) {
                breaker.trip(now, makerPrice);
                haltTriggered = true;
                break;
            }
            Deque<Order> queue = best.getValue();
            Order maker = queue.peekFirst();
            if (maker.accountId().equals(incoming.accountId())) {
                // Prevención de auto-cruce: se cancela la orden en reposo y se sigue con el siguiente maker.
                removeHead(opposite, best);
                maker.cancel(CancelReason.SELF_TRADE_PREVENTION);
                selfTradeCancelled.add(maker);
                continue;
            }
            Quantity quantity = incoming.remaining().min(maker.remaining());
            incoming.fill(quantity);
            maker.fill(quantity);
            trades.add(tradeBetween(incoming, maker, makerPrice, quantity, now, tradeSequence.getAsLong()));
            breaker.recordTrade(makerPrice, now);
            lastPrice = makerPrice;
            touched.put(maker.id(), maker);
            if (!maker.isActive()) {
                removeHead(opposite, best);
            }
        }

        if (incoming.isActive() && incoming.remaining().isPositive()) {
            if (haltTriggered) {
                incoming.cancel(CancelReason.PRICE_BAND);
            } else if (incoming.type() == OrderType.MARKET) {
                incoming.cancel(protectionReached ? CancelReason.MARKET_PROTECTION : CancelReason.MARKET_NO_LIQUIDITY);
            } else if (incoming.tif() == TimeInForce.IOC) {
                incoming.cancel(CancelReason.IOC_REMAINDER);
            } else if (incoming.tif() == TimeInForce.FOK) {
                // No debería ocurrir: la liquidez se comprobó antes. Se cancela por prudencia.
                incoming.cancel(CancelReason.FOK_INSUFFICIENT_LIQUIDITY);
            } else {
                place(incoming);
            }
        }
        if (!incoming.isActive()) {
            archive(incoming);
        }
        return new MatchResult(incoming, trades, List.copyOf(touched.values()), haltTriggered, selfTradeCancelled);
    }

    /** Saca la primera orden del mejor nivel (ya terminada o por terminar) y archiva; borra el nivel si queda vacío. */
    private void removeHead(NavigableMap<Price, Deque<Order>> side, Map.Entry<Price, Deque<Order>> level) {
        Order head = level.getValue().pollFirst();
        resting.remove(head.id());
        archive(head);
        if (level.getValue().isEmpty()) {
            side.remove(level.getKey());
        }
    }

    private Trade tradeBetween(Order incoming, Order maker, Price price, Quantity quantity, Instant now, long seq) {
        Order buy = incoming.side() == Side.BUY ? incoming : maker;
        Order sell = incoming.side() == Side.SELL ? incoming : maker;
        return new Trade(TradeId.next(seq), ticker, price, quantity, buy.id(), sell.id(), buy.accountId(),
                sell.accountId(), incoming.side(), now, seq);
    }

    /**
     * Liquidez contraria que la orden podría tomar respetando su límite (o protección), la banda de precios y sin
     * contar las órdenes de su propia cuenta (que la prevención de auto-cruce cancelaría en lugar de casar).
     */
    private Quantity crossableLiquidity(Order incoming, PriceBand band) {
        Quantity total = Quantity.zero();
        for (Map.Entry<Price, Deque<Order>> level : sideOf(incoming.side().opposite()).entrySet()) {
            Price price = level.getKey();
            if (!incoming.acceptsPrice(price) || !band.contains(price)) {
                break;
            }
            for (Order order : level.getValue()) {
                if (!order.accountId().equals(incoming.accountId())) {
                    total = total.plus(order.remaining());
                }
            }
            if (total.compareTo(incoming.remaining()) >= 0) {
                break;
            }
        }
        return total;
    }

    /** Cancela una orden en reposo por petición del usuario. */
    public Order cancel(OrderId orderId, Instant now) {
        return cancel(orderId, CancelReason.USER, now);
    }

    public Order cancel(OrderId orderId, CancelReason reason, Instant now) {
        Objects.requireNonNull(orderId, "orderId");
        Order order = resting.remove(orderId);
        if (order == null) {
            throw new OrderNotFoundException(orderId);
        }
        Price price = order.limitPrice().orElseThrow();
        NavigableMap<Price, Deque<Order>> side = sideOf(order.side());
        Deque<Order> queue = side.get(price);
        queue.remove(order);
        if (queue.isEmpty()) {
            side.remove(price);
        }
        order.cancel(reason);
        archive(order);
        return order;
    }

    /**
     * Reconstruye el libro desde persistencia sin casar. Una orden activa (LIMIT GTC) se coloca en su nivel
     * respetando su {@code sequence}; una terminada se guarda solo para consulta.
     */
    public void restore(Order order) {
        Objects.requireNonNull(order, "order");
        if (!order.ticker().equals(ticker)) {
            throw new InvalidOrderException("La orden " + order.id() + " no es de " + ticker);
        }
        if (!order.isActive()) {
            archive(order);
            return;
        }
        if (order.type() != OrderType.LIMIT || order.tif() != TimeInForce.GTC) {
            throw new InvalidOrderException("Solo una LIMIT GTC activa puede descansar en el libro: " + order.id());
        }
        if (resting.containsKey(order.id())) {
            throw new InvalidOrderException("Orden duplicada: " + order.id());
        }
        Price price = order.limitPrice().orElseThrow();
        NavigableMap<Price, Deque<Order>> side = sideOf(order.side());
        Order opposite = sideOf(order.side().opposite()).isEmpty() ? null
                : sideOf(order.side().opposite()).firstEntry().getValue().peekFirst();
        if (opposite != null && order.acceptsPrice(opposite.limitPrice().orElseThrow())) {
            throw new InvalidOrderException("Restaurar " + order.id() + " dejaría el libro cruzado");
        }
        Deque<Order> queue = side.computeIfAbsent(price, p -> new ArrayDeque<>());
        if (queue.isEmpty() || queue.peekLast().sequence() <= order.sequence()) {
            queue.addLast(order);
        } else {
            List<Order> sorted = new ArrayList<>(queue);
            sorted.add(order);
            sorted.sort(Comparator.comparingLong(Order::sequence));
            queue.clear();
            queue.addAll(sorted);
        }
        resting.put(order.id(), order);
    }

    /** Guarda una orden terminada que nunca llegó a casar (p. ej. rechazada por riesgo) para poder consultarla. */
    public void recordClosed(Order order) {
        Objects.requireNonNull(order, "order");
        if (order.isActive()) {
            throw new InvalidOrderException("La orden " + order.id() + " sigue activa");
        }
        archive(order);
    }

    public BookSnapshot snapshot(int depth, Instant now) {
        if (depth < 0) {
            throw new IllegalArgumentException("depth < 0");
        }
        MarketStatus status = breaker.status(now);
        Optional<Money> spread = bestBid().flatMap(bid -> bestAsk().map(ask -> Money.of(ask.value().subtract(bid.value()))));
        return new BookSnapshot(ticker, levels(bids, depth), levels(asks, depth), lastPrice(), spread, status,
                breaker.haltedUntil());
    }

    private static List<Level> levels(NavigableMap<Price, Deque<Order>> side, int depth) {
        List<Level> levels = new ArrayList<>();
        for (Map.Entry<Price, Deque<Order>> entry : side.entrySet()) {
            if (levels.size() >= depth) {
                break;
            }
            Quantity total = Quantity.zero();
            for (Order order : entry.getValue()) {
                total = total.plus(order.remaining());
            }
            levels.add(new Level(entry.getKey(), total, entry.getValue().size()));
        }
        return levels;
    }

    public Optional<Price> bestBid() {
        return bids.isEmpty() ? Optional.empty() : Optional.of(bids.firstKey());
    }

    public Optional<Price> bestAsk() {
        return asks.isEmpty() ? Optional.empty() : Optional.of(asks.firstKey());
    }

    /** Punto medio entre mejor bid y mejor ask, si ambos existen. */
    public Optional<Price> mid() {
        return bestBid().flatMap(bid -> bestAsk().map(ask -> Price.midpoint(bid, ask)));
    }

    /** Órdenes en reposo: bids de mejor a peor y luego asks de mejor a peor, FIFO dentro de cada nivel. */
    public List<Order> openOrders() {
        List<Order> orders = new ArrayList<>(resting.size());
        bids.values().forEach(orders::addAll);
        asks.values().forEach(orders::addAll);
        return orders;
    }

    /** Busca entre las órdenes en reposo y las terminadas recientes. */
    public Optional<Order> find(OrderId orderId) {
        Order order = resting.get(orderId);
        return order != null ? Optional.of(order) : Optional.ofNullable(closed.get(orderId));
    }

    /** Órdenes terminadas recientes (las más antiguas primero), acotadas a {@value #CLOSED_ORDERS_RETAINED}. */
    public List<Order> closedOrders() {
        return List.copyOf(closed.values());
    }

    public MarketStatus status(Instant now) {
        return breaker.status(now);
    }

    public Ticker ticker() {
        return ticker;
    }

    public Optional<Price> lastPrice() {
        return Optional.ofNullable(lastPrice);
    }

    public VolatilityCircuitBreaker breaker() {
        return breaker;
    }

    private void place(Order order) {
        Price price = order.limitPrice().orElseThrow();
        sideOf(order.side()).computeIfAbsent(price, p -> new ArrayDeque<>()).addLast(order);
        resting.put(order.id(), order);
    }

    private void archive(Order order) {
        closed.put(order.id(), order);
    }

    private NavigableMap<Price, Deque<Order>> sideOf(Side side) {
        return side == Side.BUY ? bids : asks;
    }
}
