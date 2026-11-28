package dev.pedrogomez.bookaf.application.contract;

import dev.pedrogomez.bookaf.application.port.in.SubmitOrderResult;
import dev.pedrogomez.bookaf.application.port.out.IdempotencyStore;
import dev.pedrogomez.bookaf.application.port.out.StoredResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static dev.pedrogomez.bookaf.application.contract.ContractFixtures.submitResult;
import static org.assertj.core.api.Assertions.assertThat;

/** Contrato de {@link IdempotencyStore}. */
public abstract class IdempotencyStoreContract {

    protected IdempotencyStore store;

    protected abstract IdempotencyStore createStore();

    @BeforeEach
    void setUpStore() {
        store = createStore();
        store.reset();
    }

    @Test
    @DisplayName("una clave desconocida no tiene resultado")
    void unknownKey() {
        assertThat(store.find("no-existe")).isEmpty();
    }

    @Test
    @DisplayName("save + find devuelve la huella y el resultado completos")
    void roundTrip() {
        SubmitOrderResult result = submitResult(1);
        store.save("clave-1", "huella-1", result);

        StoredResult stored = store.find("clave-1").orElseThrow();
        assertThat(stored.fingerprint()).isEqualTo("huella-1");
        assertThat(stored.result()).isEqualTo(result);
    }

    @Test
    @DisplayName("las claves son independientes")
    void keysAreIndependent() {
        store.save("a", "fa", submitResult(1));
        store.save("b", "fb", submitResult(2));

        assertThat(store.find("a")).hasValueSatisfying(s -> assertThat(s.fingerprint()).isEqualTo("fa"));
        assertThat(store.find("b")).hasValueSatisfying(s -> assertThat(s.result()).isEqualTo(submitResult(2)));
    }

    @Test
    @DisplayName("reset olvida todas las claves")
    void resetClears() {
        store.save("a", "fa", submitResult(1));
        store.reset();
        assertThat(store.find("a")).isEmpty();
    }
}
