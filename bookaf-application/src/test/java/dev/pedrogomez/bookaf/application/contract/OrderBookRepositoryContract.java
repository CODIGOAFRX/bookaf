package dev.pedrogomez.bookaf.application.contract;

import dev.pedrogomez.bookaf.application.port.out.OrderBookRepository;
import dev.pedrogomez.bookaf.domain.book.OrderBook;
import dev.pedrogomez.bookaf.domain.book.UnknownTickerException;
import dev.pedrogomez.bookaf.domain.order.Order;
import dev.pedrogomez.bookaf.domain.order.OrderStatus;
import dev.pedrogomez.bookaf.domain.order.Side;
import dev.pedrogomez.bookaf.domain.shared.OrderId;
import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Quantity;
import dev.pedrogomez.bookaf.domain.shared.Ticker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static dev.pedrogomez.bookaf.application.contract.ContractFixtures.ALICE;
import static dev.pedrogomez.bookaf.application.contract.ContractFixtures.BKAF;
import static dev.pedrogomez.bookaf.application.contract.ContractFixtures.BOB;
import static dev.pedrogomez.bookaf.application.contract.ContractFixtures.NOVA;
import static dev.pedrogomez.bookaf.application.contract.ContractFixtures.ORBX;
import static dev.pedrogomez.bookaf.application.contract.ContractFixtures.T0;
import static dev.pedrogomez.bookaf.application.contract.ContractFixtures.limit;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Contrato de {@link OrderBookRepository}. Cada implementación aporta {@link #createRepository()}. */
public abstract class OrderBookRepositoryContract {

    protected OrderBookRepository repository;

    /** Repositorio listo para usar; la suite llama a {@code resetAll} antes de cada test. */
    protected abstract OrderBookRepository createRepository();

    @BeforeEach
    void setUpRepository() {
        repository = createRepository();
        repository.resetAll(ContractFixtures.openingPrices());
    }

    @Test
    @DisplayName("resetAll deja los tickers en orden alfabético")
    void resetAllListsTickersAlphabetically() {
        assertThat(repository.tickers()).containsExactly(BKAF, NOVA, ORBX);
    }

    @Test
    @DisplayName("un libro recién reseteado está vacío y su último precio es el de apertura")
    void freshBookIsEmptyWithOpeningPrice() {
        OrderBook book = repository.load(NOVA);
        assertThat(book.ticker()).isEqualTo(NOVA);
        assertThat(book.openOrders()).isEmpty();
        assertThat(book.lastPrice()).contains(Price.of("42.50"));
    }

    @Test
    @DisplayName("cargar un ticker que no cotiza lanza UnknownTickerException")
    void unknownTickerThrows() {
        assertThatThrownBy(() -> repository.load(Ticker.of("ZZZ"))).isInstanceOf(UnknownTickerException.class);
    }

    @Test
    @DisplayName("save + load conserva las órdenes en reposo con prioridad precio-tiempo")
    void preservesPriceTimePriority() {
        OrderBook book = repository.load(BKAF);
        book.submit(limit(1, ALICE, BKAF, Side.BUY, "99.00", 5), T0);
        book.submit(limit(2, BOB, BKAF, Side.BUY, "99.00", 7), T0);
        book.submit(limit(3, ALICE, BKAF, Side.BUY, "99.50", 1), T0);
        book.submit(limit(4, BOB, BKAF, Side.SELL, "101.00", 3), T0);
        repository.save(book);

        OrderBook loaded = repository.load(BKAF);
        assertThat(loaded.openOrders()).extracting(Order::id)
                .containsExactly(OrderId.next(3), OrderId.next(1), OrderId.next(2), OrderId.next(4));
        assertThat(loaded.bestBid()).contains(Price.of("99.50"));
        assertThat(loaded.bestAsk()).contains(Price.of("101.00"));
        Order second = loaded.find(OrderId.next(2)).orElseThrow();
        assertThat(second.accountId()).isEqualTo(BOB);
        assertThat(second.original()).isEqualTo(Quantity.of(7));
        assertThat(second.sequence()).isEqualTo(2);
        assertThat(second.acceptedAt()).isEqualTo(T0.plusMillis(2));
    }

    @Test
    @DisplayName("save + load conserva ejecuciones parciales, último precio y órdenes terminadas")
    void preservesPartialFillsAndLastPrice() {
        OrderBook book = repository.load(BKAF);
        book.submit(limit(1, BOB, BKAF, Side.SELL, "100.50", 10), T0);
        book.submit(limit(2, ALICE, BKAF, Side.BUY, "100.50", 4), T0);
        repository.save(book);

        OrderBook loaded = repository.load(BKAF);
        Order maker = loaded.find(OrderId.next(1)).orElseThrow();
        assertThat(maker.status()).isEqualTo(OrderStatus.PARTIALLY_FILLED);
        assertThat(maker.filled()).isEqualTo(Quantity.of(4));
        assertThat(maker.remaining()).isEqualTo(Quantity.of(6));
        assertThat(loaded.lastPrice()).contains(Price.of("100.50"));
        assertThat(loaded.find(OrderId.next(2))).hasValueSatisfying(o -> assertThat(o.status()).isEqualTo(OrderStatus.FILLED));
    }

    @Test
    @DisplayName("cada libro se guarda por separado")
    void booksAreIndependent() {
        OrderBook bkaf = repository.load(BKAF);
        bkaf.submit(limit(1, ALICE, BKAF, Side.BUY, "99.00", 5), T0);
        repository.save(bkaf);

        assertThat(repository.load(NOVA).openOrders()).isEmpty();
        assertThat(repository.load(BKAF).openOrders()).hasSize(1);
    }

    @Test
    @DisplayName("resetAll descarta las órdenes anteriores")
    void resetAllDiscardsOrders() {
        OrderBook book = repository.load(BKAF);
        book.submit(limit(1, ALICE, BKAF, Side.BUY, "99.00", 5), T0);
        repository.save(book);

        repository.resetAll(ContractFixtures.openingPrices());

        assertThat(repository.load(BKAF).openOrders()).isEmpty();
        assertThat(repository.load(BKAF).lastPrice()).contains(Price.of("100.00"));
    }
}
