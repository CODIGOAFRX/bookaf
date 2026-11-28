package dev.pedrogomez.bookaf.adapter.out.jpa;

import dev.pedrogomez.bookaf.adapter.out.jpa.entity.BookEntity;
import dev.pedrogomez.bookaf.adapter.out.jpa.entity.OrderEntity;
import dev.pedrogomez.bookaf.adapter.out.jpa.repository.BookJpaRepository;
import dev.pedrogomez.bookaf.adapter.out.jpa.repository.OrderJpaRepository;
import dev.pedrogomez.bookaf.application.port.out.OrderBookRepository;
import dev.pedrogomez.bookaf.domain.book.OrderBook;
import dev.pedrogomez.bookaf.domain.book.UnknownTickerException;
import dev.pedrogomez.bookaf.domain.breaker.BreakerConfig;
import dev.pedrogomez.bookaf.domain.order.CancelReason;
import dev.pedrogomez.bookaf.domain.order.Order;
import dev.pedrogomez.bookaf.domain.order.OrderStatus;
import dev.pedrogomez.bookaf.domain.shared.OrderId;
import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Ticker;
import jakarta.persistence.EntityManager;
import org.springframework.data.domain.Limit;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Libros de órdenes en PostgreSQL con una caché <em>write-through</em> en memoria.
 *
 * <ul>
 *   <li><b>Caché confirmada:</b> un {@link OrderBook} por ticker con el estado ya confirmado en la base. Se rellena
 *       la primera vez que se pide un ticker, reconstruyendo el libro desde {@code orders} con
 *       {@link OrderBook#restore} (activas y las {@value #CLOSED_ORDERS_TO_RESTORE} terminadas más recientes) y
 *       {@code books.last_price}. El estado del breaker no se persiste (ADR 0003): tras reconstruir arranca limpio.</li>
 *   <li><b>Staging por transacción:</b> {@link #save} escribe en la base el diff de órdenes (altas e
 *       ejecuciones/cancelaciones) y deja el libro en un área ligada a la transacción. Solo al confirmar
 *       ({@code afterCommit}) pasa a la caché confirmada; si hay rollback se descarta, así la caché nunca refleja
 *       escrituras deshechas ni las ven otros hilos antes de tiempo.</li>
 *   <li>{@link #load} devuelve siempre una copia profunda: los cambios del llamante no tocan la caché hasta
 *       {@link #save}.</li>
 * </ul>
 */
public final class JpaOrderBookRepository implements OrderBookRepository {

    /** Igual que lo que retiene el dominio: más no serviría porque {@link OrderBook} descarta las antiguas. */
    static final int CLOSED_ORDERS_TO_RESTORE = 1_000;

    private static final List<String> ACTIVE = Arrays.stream(OrderStatus.values())
            .filter(OrderStatus::isActive).map(Enum::name).toList();
    private static final List<String> CLOSED = Arrays.stream(OrderStatus.values())
            .filter(s -> !s.isActive()).map(Enum::name).toList();

    /** Lo que cambia de una orden ya persistida. */
    private record OrderState(OrderStatus status, long filled, Optional<CancelReason> cancelReason) {
        static OrderState of(Order order) {
            return new OrderState(order.status(), order.filled().units(), order.cancelReason());
        }
    }

    /** Libro y foto de lo que hay en la base para él (para calcular el diff en {@link #save}). */
    private record CachedBook(OrderBook book, Map<OrderId, OrderState> persisted, Optional<Price> lastPrice) {
    }

    /** Cambios de la transacción en curso, aún sin confirmar. */
    private static final class Staging {
        final Map<Ticker, CachedBook> books = new TreeMap<>();
        boolean reset;
    }

    private final JpaSupport jpa;
    private final BookJpaRepository bookRows;
    private final OrderJpaRepository orderRows;
    private final BreakerConfig breakerConfig;
    private final Map<Ticker, CachedBook> committed = new ConcurrentHashMap<>();
    /** Clave del recurso de staging en {@link TransactionSynchronizationManager}; única por instancia. */
    private final Object stagingKey = new Object();

    public JpaOrderBookRepository(EntityManager em, PlatformTransactionManager transactionManager,
                                  BookJpaRepository bookRows, OrderJpaRepository orderRows,
                                  BreakerConfig breakerConfig) {
        this.jpa = new JpaSupport(em, transactionManager);
        this.bookRows = Objects.requireNonNull(bookRows, "bookRows");
        this.orderRows = Objects.requireNonNull(orderRows, "orderRows");
        this.breakerConfig = Objects.requireNonNull(breakerConfig, "breakerConfig");
    }

    @Override
    public OrderBook load(Ticker ticker) {
        Objects.requireNonNull(ticker, "ticker");
        // La excepción se lanza fuera de la plantilla para no marcar como rollback-only la transacción externa.
        CachedBook current = jpa.inTx(() -> current(ticker));
        if (current == null) {
            throw new UnknownTickerException(ticker);
        }
        return current.book().copy();
    }

    @Override
    public void save(OrderBook book) {
        Objects.requireNonNull(book, "book");
        boolean saved = jpa.inTx(() -> {
            CachedBook base = current(book.ticker());
            if (base == null) {
                return false;
            }
            EntityManager em = jpa.em();
            Map<OrderId, OrderState> persisted = new HashMap<>();
            List<Order> orders = new ArrayList<>(book.openOrders());
            orders.addAll(book.closedOrders());
            for (Order order : orders) {
                OrderState state = OrderState.of(order);
                OrderState before = base.persisted().get(order.id());
                if (!state.equals(before)) {
                    OrderEntity row = em.find(OrderEntity.class, order.id().value());
                    if (row == null) {
                        em.persist(OrderMapper.toNewEntity(order));
                    } else {
                        OrderMapper.updateState(row, order);
                    }
                }
                persisted.put(order.id(), state);
            }
            if (!book.lastPrice().equals(base.lastPrice()) && book.lastPrice().isPresent()) {
                BookEntity row = em.find(BookEntity.class, book.ticker().symbol());
                row.setLastPrice(book.lastPrice().get().value());
            }
            staging(true).books.put(book.ticker(), new CachedBook(book.copy(), persisted, book.lastPrice()));
            return true;
        });
        if (!saved) {
            throw new UnknownTickerException(book.ticker());
        }
    }

    @Override
    public List<Ticker> tickers() {
        return jpa.inTx(() -> {
            Staging staging = staging(false);
            if (staging != null && staging.reset) {
                return List.copyOf(staging.books.keySet());
            }
            return bookRows.findAllTickers().stream().map(Ticker::of).toList();
        });
    }

    @Override
    public void resetAll(Map<Ticker, Price> openingPrices) {
        Objects.requireNonNull(openingPrices, "openingPrices");
        jpa.inTx(() -> {
            jpa.truncate("orders", "books");
            Staging staging = staging(true);
            staging.reset = true;
            staging.books.clear();
            openingPrices.forEach((ticker, price) -> {
                jpa.em().persist(new BookEntity(ticker.symbol(), price.value(), price.value()));
                staging.books.put(ticker, new CachedBook(OrderBook.opening(ticker, price, breakerConfig),
                        new HashMap<>(), Optional.of(price)));
            });
            jpa.em().flush();
        });
    }

    /** Vacía la caché confirmada: el siguiente {@link #load} reconstruye desde la base. */
    public void evictCache() {
        committed.clear();
    }

    // --- caché y staging -----------------------------------------------------------------------------------------

    /** Estado vigente del libro dentro de la transacción en curso; {@code null} si el ticker no cotiza. */
    private CachedBook current(Ticker ticker) {
        Staging staging = staging(false);
        if (staging != null) {
            CachedBook staged = staging.books.get(ticker);
            if (staged != null) {
                return staged;
            }
            if (staging.reset) {
                return null;
            }
        }
        CachedBook cached = committed.get(ticker);
        if (cached != null) {
            return cached;
        }
        // Este ticker no se ha tocado en la transacción: lo que hay en la base para él está confirmado.
        CachedBook rebuilt = rebuild(ticker);
        if (rebuilt == null) {
            return null;
        }
        CachedBook previous = committed.putIfAbsent(ticker, rebuilt);
        return previous != null ? previous : rebuilt;
    }

    private CachedBook rebuild(Ticker ticker) {
        Optional<BookEntity> row = bookRows.findById(ticker.symbol());
        if (row.isEmpty()) {
            return null;
        }
        Price lastPrice = Price.of(row.get().getLastPrice());
        OrderBook book = new OrderBook(ticker, breakerConfig, Optional.of(lastPrice));
        Map<OrderId, OrderState> persisted = new HashMap<>();
        List<OrderEntity> closed = new ArrayList<>(
                orderRows.findNewestFirst(ticker.symbol(), CLOSED, Limit.of(CLOSED_ORDERS_TO_RESTORE)));
        Collections.reverse(closed);
        for (OrderEntity entity : closed) {
            Order order = OrderMapper.toDomain(entity);
            book.restore(order);
            persisted.put(order.id(), OrderState.of(order));
        }
        for (OrderEntity entity : orderRows.findOldestFirst(ticker.symbol(), ACTIVE)) {
            Order order = OrderMapper.toDomain(entity);
            book.restore(order);
            persisted.put(order.id(), OrderState.of(order));
        }
        return new CachedBook(book, persisted, Optional.of(lastPrice));
    }

    /** Staging de la transacción en curso; con {@code create} lo crea y registra su publicación tras el commit. */
    private Staging staging(boolean create) {
        Staging staging = (Staging) TransactionSynchronizationManager.getResource(stagingKey);
        if (staging != null || !create) {
            return staging;
        }
        Staging created = new Staging();
        TransactionSynchronizationManager.bindResource(stagingKey, created);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                if (created.reset) {
                    committed.clear();
                }
                committed.putAll(created.books);
            }

            @Override
            public void afterCompletion(int status) {
                // En rollback no se publica nada: la caché confirmada queda como estaba.
                TransactionSynchronizationManager.unbindResourceIfPossible(stagingKey);
            }
        });
        return created;
    }
}
