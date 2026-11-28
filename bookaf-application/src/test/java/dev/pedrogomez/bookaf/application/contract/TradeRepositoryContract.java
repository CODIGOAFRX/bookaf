package dev.pedrogomez.bookaf.application.contract;

import dev.pedrogomez.bookaf.application.port.out.TradeRepository;
import dev.pedrogomez.bookaf.domain.book.Trade;
import dev.pedrogomez.bookaf.domain.shared.TradeId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static dev.pedrogomez.bookaf.application.contract.ContractFixtures.BKAF;
import static dev.pedrogomez.bookaf.application.contract.ContractFixtures.NOVA;
import static dev.pedrogomez.bookaf.application.contract.ContractFixtures.trade;
import static org.assertj.core.api.Assertions.assertThat;

/** Contrato de {@link TradeRepository}. */
public abstract class TradeRepositoryContract {

    protected TradeRepository repository;

    protected abstract TradeRepository createRepository();

    @BeforeEach
    void setUpRepository() {
        repository = createRepository();
        repository.reset();
    }

    @Test
    @DisplayName("sin trades, recent está vacío")
    void empty() {
        assertThat(repository.recent(BKAF, 10)).isEmpty();
    }

    @Test
    @DisplayName("saveAll + recent conserva todos los campos")
    void roundTrip() {
        Trade original = trade(1, BKAF, "100.25", 4);
        repository.saveAll(List.of(original));

        assertThat(repository.recent(BKAF, 10)).containsExactly(original);
    }

    @Test
    @DisplayName("recent filtra por ticker, ordena del más nuevo al más antiguo y respeta el límite")
    void recentFiltersAndOrders() {
        repository.saveAll(List.of(trade(1, BKAF, "100.00", 1), trade(2, NOVA, "42.50", 2)));
        repository.saveAll(List.of(trade(3, BKAF, "100.10", 3), trade(4, BKAF, "100.20", 4)));

        assertThat(repository.recent(BKAF, 2)).extracting(Trade::id)
                .containsExactly(TradeId.next(4), TradeId.next(3));
        assertThat(repository.recent(BKAF, 10)).hasSize(3);
        assertThat(repository.recent(NOVA, 10)).extracting(Trade::id).containsExactly(TradeId.next(2));
    }

    @Test
    @DisplayName("saveAll con lista vacía no falla")
    void emptySaveAll() {
        repository.saveAll(List.of());
        assertThat(repository.recent(BKAF, 10)).isEmpty();
    }

    @Test
    @DisplayName("reset borra todos los trades")
    void resetClears() {
        repository.saveAll(List.of(trade(1, BKAF, "100.00", 1)));
        repository.reset();
        assertThat(repository.recent(BKAF, 10)).isEmpty();
    }
}
