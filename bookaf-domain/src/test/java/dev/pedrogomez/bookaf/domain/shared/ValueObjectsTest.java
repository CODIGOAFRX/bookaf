package dev.pedrogomez.bookaf.domain.shared;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ValueObjectsTest {

    @Test
    void moneyTieneEscalaDosYRedondeaHalfEven() {
        assertThat(Money.of("12.3").amount()).isEqualTo(new BigDecimal("12.30"));
        assertThat(Money.of("12.3").amount().scale()).isEqualTo(2);
        assertThat(Money.of("1.005").amount()).isEqualTo(new BigDecimal("1.00"));
        assertThat(Money.of("1.015").amount()).isEqualTo(new BigDecimal("1.02"));
        assertThat(Money.of("-3.50").isNegative()).isTrue();
        assertThat(Money.of(new BigDecimal("1.001"), RoundingMode.CEILING)).isEqualTo(Money.of("1.01"));
    }

    @Test
    void moneyOperaSinPerderPrecision() {
        Money a = Money.of("0.10");
        assertThat(a.plus(Money.of("0.20"))).isEqualTo(Money.of("0.30"));
        assertThat(a.minus(Money.of("0.25"))).isEqualTo(Money.of("-0.15"));
        assertThat(Money.of("10.00").times(new BigDecimal("0.0005"))).isEqualTo(Money.of("0.00"));
        assertThat(Money.of("30.00").times(new BigDecimal("0.0005"))).isEqualTo(Money.of("0.02"));
        assertThat(a.negate()).isEqualTo(Money.of("-0.10"));
        assertThat(Money.ZERO.isZero()).isTrue();
        assertThat(Money.of("1.00")).isEqualTo(Money.of("1"));
        assertThatThrownBy(() -> Money.of("abc")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void priceExigePositivoYTickDeUnCentimoSinRedondear() {
        assertThat(Price.of("100.5").value()).isEqualTo(new BigDecimal("100.50"));
        assertThat(Price.of("100.500").value()).isEqualTo(new BigDecimal("100.50"));
        assertThatThrownBy(() -> Price.of("100.001")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Price.of("0")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Price.of("-1.00")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Price.of("x")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void priceCalculaNocionalYDesviacion() {
        assertThat(Price.of("100.50").times(Quantity.of(4))).isEqualTo(Money.of("402.00"));
        assertThat(Price.of("105.00").deviationFrom(Price.of("100.00"))).isEqualTo(new BigDecimal("0.050000"));
        assertThat(Price.of("95.00").deviationFrom(Price.of("100.00"))).isEqualTo(new BigDecimal("0.050000"));
        assertThat(Price.of("1.00").deviationFrom(Price.of("3.00"))).isEqualTo(new BigDecimal("0.666667"));
        assertThat(Price.ofRounded(new BigDecimal("0.001"), RoundingMode.FLOOR)).isEqualTo(Price.of("0.01"));
        assertThat(Price.midpoint(Price.of("100.00"), Price.of("100.01"))).isEqualTo(Price.of("100.00"));
    }

    @Test
    void quantityNuncaNegativaYOfExigeMayorQueCero() {
        assertThatThrownBy(() -> Quantity.of(0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Quantity(-1)).isInstanceOf(IllegalArgumentException.class);
        assertThat(new Quantity(0).isZero()).isTrue();
        assertThat(Quantity.zero().isZero()).isTrue();
        assertThat(Quantity.of(5).minus(Quantity.of(5))).isEqualTo(Quantity.zero());
        assertThatThrownBy(() -> Quantity.of(2).minus(Quantity.of(3))).isInstanceOf(IllegalArgumentException.class);
        assertThat(Quantity.of(2).min(Quantity.of(3))).isEqualTo(Quantity.of(2));
        assertThatThrownBy(() -> Quantity.of(Long.MAX_VALUE).plus(Quantity.of(1))).isInstanceOf(ArithmeticException.class);
    }

    @Test
    void identificadoresValidanFormato() {
        assertThat(Ticker.of("BKAF").symbol()).isEqualTo("BKAF");
        assertThatThrownBy(() -> Ticker.of("bkaf")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Ticker.of("ABCDEFG")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Ticker.of("")).isInstanceOf(IllegalArgumentException.class);
        assertThat(AccountId.of("DEMO-1").value()).isEqualTo("DEMO-1");
        assertThatThrownBy(() -> AccountId.of("demo 1")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AccountId.of("A".repeat(33))).isInstanceOf(IllegalArgumentException.class);
        assertThat(OrderId.next(7).value()).isEqualTo("O-7");
        assertThat(TradeId.next(7).value()).isEqualTo("T-7");
        assertThat(EntryId.next(7).value()).isEqualTo("J-7");
        assertThatThrownBy(() -> OrderId.of(" ")).isInstanceOf(IllegalArgumentException.class);
    }
}
