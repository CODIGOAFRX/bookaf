package dev.pedrogomez.bookaf.adapter.out.jpa;

import dev.pedrogomez.bookaf.adapter.out.jpa.repository.BookJpaRepository;
import dev.pedrogomez.bookaf.adapter.out.jpa.repository.OrderJpaRepository;
import dev.pedrogomez.bookaf.application.contract.ContractFixtures;
import dev.pedrogomez.bookaf.application.port.in.EventEnvelope;
import dev.pedrogomez.bookaf.application.port.out.EventPublisher;
import dev.pedrogomez.bookaf.application.port.out.LedgerRepository;
import dev.pedrogomez.bookaf.application.port.out.OrderBookRepository;
import dev.pedrogomez.bookaf.application.port.out.TransactionRunner;
import dev.pedrogomez.bookaf.domain.book.OrderBook;
import dev.pedrogomez.bookaf.domain.breaker.BreakerConfig;
import dev.pedrogomez.bookaf.domain.order.Order;
import dev.pedrogomez.bookaf.domain.order.OrderStatus;
import dev.pedrogomez.bookaf.domain.order.Side;
import dev.pedrogomez.bookaf.domain.shared.OrderId;
import dev.pedrogomez.bookaf.domain.shared.Price;
import jakarta.persistence.EntityManagerFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.orm.jpa.SharedEntityManagerCreator;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static dev.pedrogomez.bookaf.application.contract.ContractFixtures.ALICE;
import static dev.pedrogomez.bookaf.application.contract.ContractFixtures.BKAF;
import static dev.pedrogomez.bookaf.application.contract.ContractFixtures.BOB;
import static dev.pedrogomez.bookaf.application.contract.ContractFixtures.T0;
import static dev.pedrogomez.bookaf.application.contract.ContractFixtures.deposit;
import static dev.pedrogomez.bookaf.application.contract.ContractFixtures.limit;
import static dev.pedrogomez.bookaf.application.contract.ContractFixtures.tradeEntry;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Comportamiento propio de PostgreSQL que las suites de contrato no cubren. */
@SpringBootTest(classes = JpaTestApplication.class)
@DisplayName("Adaptador JPA: inmutabilidad del diario, outbox y reconstrucción de libros")
class JpaPersistenceTest extends PostgresTestSupport {

    @Autowired
    JdbcClient jdbc;
    @Autowired
    LedgerRepository ledger;
    @Autowired
    OrderBookRepository books;
    @Autowired
    EventPublisher events;
    @Autowired
    TransactionRunner tx;
    @Autowired
    EntityManagerFactory emf;
    @Autowired
    PlatformTransactionManager transactionManager;
    @Autowired
    BookJpaRepository bookRows;
    @Autowired
    OrderJpaRepository orderRows;

    @BeforeEach
    void cleanUp() {
        ledger.reset();
        books.resetAll(ContractFixtures.openingPrices());
        jdbc.sql("TRUNCATE TABLE outbox RESTART IDENTITY").update();
    }

    @Test
    @DisplayName("el trigger rechaza UPDATE y DELETE en ledger_entries")
    void ledgerEntriesAreImmutable() {
        ledger.append(deposit(ALICE, "100.00"));

        assertThatThrownBy(() -> jdbc.sql("UPDATE ledger_entries SET description = 'manipulado'").update())
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("El libro diario es inmutable");
        assertThatThrownBy(() -> jdbc.sql("DELETE FROM ledger_entries").update())
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("El libro diario es inmutable");
        assertThat(ledger.recent(10)).hasSize(1);
        assertThat(ledger.verify().ok()).isTrue();
    }

    @Test
    @DisplayName("el trigger rechaza UPDATE y DELETE en ledger_postings")
    void ledgerPostingsAreImmutable() {
        ledger.append(tradeEntry(1));

        assertThatThrownBy(() -> jdbc.sql("UPDATE ledger_postings SET amount = amount + 1").update())
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("El libro diario es inmutable");
        assertThatThrownBy(() -> jdbc.sql("DELETE FROM ledger_postings").update())
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("El libro diario es inmutable");
        assertThat(jdbc.sql("SELECT count(*) FROM ledger_postings").query(Long.class).single()).isEqualTo(5L);
    }

    @Test
    @DisplayName("TRUNCATE sigue permitido para el reset de demo")
    void truncateIsAllowed() {
        ledger.append(deposit(ALICE, "100.00"));
        ledger.reset();
        assertThat(jdbc.sql("SELECT count(*) FROM ledger_entries").query(Long.class).single()).isZero();
    }

    @Test
    @DisplayName("el outbox guarda el evento con su payload JSON solo si la transacción se confirma")
    void outboxIsTransactional() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("ticker", "BKAF");
        payload.put("quantity", 4L);
        payload.put("price", "100.25");
        payload.put("levels", List.of(Map.of("price", "99.00", "orders", 2)));
        EventEnvelope committed = new EventEnvelope(UUID.randomUUID().toString(), EventEnvelope.TRADE_EXECUTED,
                Instant.parse("2026-11-28T09:00:00.123456Z"), payload);
        EventEnvelope rolledBack = new EventEnvelope(UUID.randomUUID().toString(), EventEnvelope.ORDER_ACCEPTED,
                T0, Map.of("orderId", "O-1"));

        tx.inTransaction(() -> {
            events.publish(committed);
            return null;
        });
        assertThatThrownBy(() -> tx.inTransaction(() -> {
            events.publish(rolledBack);
            throw new IllegalStateException("rollback");
        })).isInstanceOf(IllegalStateException.class);

        List<Map<String, Object>> rows = jdbc.sql(
                "SELECT event_id, type, occurred_at, payload->>'price' AS price, "
                        + "(payload->>'quantity')::bigint AS quantity, payload->'levels'->0->>'price' AS level, "
                        + "published_at FROM outbox ORDER BY id").query().listOfRows();
        assertThat(rows).hasSize(1);
        Map<String, Object> row = rows.getFirst();
        assertThat(row.get("event_id")).isEqualTo(committed.id());
        assertThat(row.get("type")).isEqualTo(EventEnvelope.TRADE_EXECUTED);
        assertThat(row.get("price")).isEqualTo("100.25");
        assertThat(row.get("quantity")).isEqualTo(4L);
        assertThat(row.get("level")).isEqualTo("99.00");
        assertThat(row.get("published_at")).isNull();
        Instant occurredAt = jdbc.sql("SELECT occurred_at FROM outbox").query(java.time.OffsetDateTime.class)
                .single().toInstant();
        assertThat(occurredAt).isEqualTo(committed.occurredAt());
    }

    @Test
    @DisplayName("una instancia nueva (arranque) reconstruye el libro desde orders con restore")
    void rebuildsBooksFromOrdersOnStartup() {
        OrderBook book = books.load(BKAF);
        book.submit(limit(1, BOB, BKAF, Side.SELL, "100.50", 10), T0);
        book.submit(limit(2, ALICE, BKAF, Side.BUY, "100.50", 4), T0);
        book.submit(limit(3, ALICE, BKAF, Side.BUY, "99.00", 5), T0);
        book.submit(limit(4, BOB, BKAF, Side.BUY, "99.00", 7), T0);
        book.cancel(OrderId.next(3), T0);
        books.save(book);

        JpaOrderBookRepository fresh = new JpaOrderBookRepository(
                SharedEntityManagerCreator.createSharedEntityManager(emf), transactionManager, bookRows, orderRows,
                BreakerConfig.DEFAULT);
        OrderBook rebuilt = fresh.load(BKAF);

        assertThat(rebuilt.openOrders()).extracting(Order::id).containsExactly(OrderId.next(4), OrderId.next(1));
        assertThat(rebuilt.lastPrice()).contains(Price.of("100.50"));
        assertThat(rebuilt.find(OrderId.next(1))).hasValueSatisfying(o -> {
            assertThat(o.status()).isEqualTo(OrderStatus.PARTIALLY_FILLED);
            assertThat(o.remaining().units()).isEqualTo(6);
        });
        assertThat(rebuilt.find(OrderId.next(2))).hasValueSatisfying(o ->
                assertThat(o.status()).isEqualTo(OrderStatus.FILLED));
        assertThat(rebuilt.find(OrderId.next(3))).hasValueSatisfying(o ->
                assertThat(o.status()).isEqualTo(OrderStatus.CANCELLED));
        assertThat(fresh.tickers()).containsExactlyElementsOf(books.tickers());

        // Y el diff de save sobre el libro reconstruido sigue funcionando.
        rebuilt.cancel(OrderId.next(4), T0);
        fresh.save(rebuilt);
        assertThat(jdbc.sql("SELECT status FROM orders WHERE id = 'O-4'").query(String.class).single())
                .isEqualTo("CANCELLED");
    }

    @Test
    @DisplayName("un rollback no deja en la caché los cambios del libro ni a medias en la base")
    void rollbackDoesNotLeakIntoCache() {
        OrderBook base = books.load(BKAF);
        base.submit(limit(1, BOB, BKAF, Side.SELL, "101.00", 10), T0);
        books.save(base);

        assertThatThrownBy(() -> tx.inTransaction(() -> {
            OrderBook book = books.load(BKAF);
            book.submit(limit(2, ALICE, BKAF, Side.BUY, "101.00", 10), T0);
            books.save(book);
            assertThat(books.load(BKAF).openOrders()).isEmpty();
            throw new IllegalStateException("rollback");
        })).isInstanceOf(IllegalStateException.class);

        OrderBook after = books.load(BKAF);
        assertThat(after.openOrders()).extracting(Order::id).containsExactly(OrderId.next(1));
        assertThat(after.lastPrice()).contains(Price.of("100.00"));
        assertThat(jdbc.sql("SELECT count(*) FROM orders").query(Long.class).single()).isEqualTo(1L);
    }
}
