package dev.pedrogomez.bookaf.application.contract;

import dev.pedrogomez.bookaf.application.port.out.SequencePort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Contrato de {@link SequencePort}. Usa nombres únicos para no depender del estado previo. */
public abstract class SequencePortContract {

    protected SequencePort sequences;

    protected abstract SequencePort createSequencePort();

    @BeforeEach
    void setUpSequences() {
        sequences = createSequencePort();
    }

    private static String freshName() {
        return "t-" + UUID.randomUUID().toString().substring(0, 8);
    }

    @Test
    @DisplayName("una secuencia nueva empieza en 1 y crece de uno en uno")
    void startsAtOneAndIncrements() {
        String name = freshName();
        assertThat(sequences.next(name)).isEqualTo(1);
        assertThat(sequences.next(name)).isEqualTo(2);
        assertThat(sequences.next(name)).isEqualTo(3);
    }

    @Test
    @DisplayName("las secuencias con distinto nombre son independientes")
    void namesAreIndependent() {
        String a = freshName();
        String b = freshName();
        sequences.next(a);
        sequences.next(a);
        assertThat(sequences.next(b)).isEqualTo(1);
        assertThat(sequences.next(a)).isEqualTo(3);
    }

    @Test
    @DisplayName("las secuencias estándar de órdenes y trades son estrictamente crecientes")
    void standardSequencesIncrease() {
        long order = sequences.next(SequencePort.ORDER);
        long trade = sequences.next(SequencePort.TRADE);
        assertThat(sequences.next(SequencePort.ORDER)).isGreaterThan(order);
        assertThat(sequences.next(SequencePort.TRADE)).isGreaterThan(trade);
    }
}
