package dev.pedrogomez.bookaf.domain.breaker;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Optional;

import static dev.pedrogomez.bookaf.domain.Fixtures.T0;
import static dev.pedrogomez.bookaf.domain.Fixtures.px;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VolatilityCircuitBreakerTest {

    private final VolatilityCircuitBreaker breaker =
            new VolatilityCircuitBreaker(BreakerConfig.DEFAULT, Optional.of(px("100.00")));

    @Test
    void sinReferenciaLaBandaEsAbierta() {
        VolatilityCircuitBreaker vacio = new VolatilityCircuitBreaker(BreakerConfig.DEFAULT);
        assertThat(vacio.band(T0).isOpen()).isTrue();
        assertThat(vacio.band(T0).contains(px("0.01"))).isTrue();
        vacio.recordTrade(px("50.00"), T0);
        assertThat(vacio.band(T0)).isEqualTo(PriceBand.of(px("45.00"), px("55.00")));
    }

    @Test
    void bandaDelDiezPorCientoInclusivaYRedondeadaHaciaDentro() {
        PriceBand band = breaker.band(T0);
        assertThat(band).isEqualTo(PriceBand.of(px("90.00"), px("110.00")));
        assertThat(band.contains(px("90.00"))).isTrue();
        assertThat(band.contains(px("89.99"))).isFalse();
        assertThat(band.contains(px("110.01"))).isFalse();

        VolatilityCircuitBreaker raro = new VolatilityCircuitBreaker(BreakerConfig.DEFAULT, Optional.of(px("42.55")));
        // 38,295 → 38,30 (CEILING) · 46,805 → 46,80 (FLOOR)
        assertThat(raro.band(T0)).isEqualTo(PriceBand.of(px("38.30"), px("46.80")));
    }

    @Test
    void laReferenciaEsElPrecioMasAntiguoDeLaVentana() {
        breaker.recordTrade(px("105.00"), T0);
        breaker.recordTrade(px("108.00"), T0.plusSeconds(10));
        assertThat(breaker.referencePrice(T0.plusSeconds(10))).contains(px("100.00"));
        // En el borde exacto de la ventana (30 s) el tick sigue dentro.
        assertThat(breaker.referencePrice(T0.plusSeconds(30))).contains(px("100.00"));
        // Fuera de la ventana sale el ancla y el trade a 105; queda el de 108.
        assertThat(breaker.referencePrice(T0.plusSeconds(31))).contains(px("108.00"));
        assertThat(breaker.referencePrice(T0.plusSeconds(41))).contains(px("108.00"));
    }

    @Test
    void tripDetieneDuranteElCooldownYReanudaSolo() {
        breaker.trip(T0, px("89.00"));
        assertThat(breaker.status(T0)).isEqualTo(MarketStatus.HALTED);
        assertThat(breaker.status(T0.plus(Duration.ofMillis(14_999)))).isEqualTo(MarketStatus.HALTED);
        assertThat(breaker.haltedUntil()).contains(T0.plusSeconds(15));

        assertThat(breaker.status(T0.plusSeconds(15))).isEqualTo(MarketStatus.OPEN);
        assertThat(breaker.haltedUntil()).isEmpty();

        assertThat(breaker.drainTransitions()).satisfiesExactly(
                halt -> {
                    assertThat(halt.isHalt()).isTrue();
                    assertThat(halt.at()).isEqualTo(T0);
                    assertThat(halt.haltedUntil()).contains(T0.plusSeconds(15));
                    assertThat(halt.referencePrice()).contains(px("100.00"));
                    assertThat(halt.triggerPrice()).contains(px("89.00"));
                },
                resume -> {
                    assertThat(resume.status()).isEqualTo(MarketStatus.OPEN);
                    assertThat(resume.at()).isEqualTo(T0.plusSeconds(15));
                });
        assertThat(breaker.drainTransitions()).isEmpty();
    }

    @Test
    void tripMientrasEstaDetenidoNoHaceNada() {
        breaker.trip(T0);
        breaker.trip(T0.plusSeconds(10));
        assertThat(breaker.haltedUntil()).contains(T0.plusSeconds(15));
        assertThat(breaker.drainTransitions()).hasSize(1);
    }

    @Test
    void alReanudarLimpiaLaVentanaYTomaElUltimoPrecio() {
        breaker.recordTrade(px("95.00"), T0);
        breaker.recordTrade(px("91.00"), T0);
        breaker.trip(T0);
        assertThat(breaker.status(T0.plusSeconds(15))).isEqualTo(MarketStatus.OPEN);
        assertThat(breaker.referencePrice(T0.plusSeconds(15))).contains(px("91.00"));
        assertThat(breaker.band(T0.plusSeconds(15))).isEqualTo(PriceBand.of(px("81.90"), px("100.10")));
    }

    @Test
    void copiaIndependiente() {
        VolatilityCircuitBreaker copia = breaker.copy();
        copia.trip(T0);
        assertThat(breaker.status(T0)).isEqualTo(MarketStatus.OPEN);
        assertThat(copia.status(T0)).isEqualTo(MarketStatus.HALTED);
    }

    @Test
    void configValidaRangos() {
        assertThatThrownBy(() -> new BreakerConfig(BigDecimal.ZERO, Duration.ofSeconds(1), Duration.ofSeconds(1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new BreakerConfig(BigDecimal.ONE, Duration.ofSeconds(1), Duration.ofSeconds(1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new BreakerConfig(new BigDecimal("0.1"), Duration.ZERO, Duration.ofSeconds(1)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
