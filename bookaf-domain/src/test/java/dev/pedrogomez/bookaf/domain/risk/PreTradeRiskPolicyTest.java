package dev.pedrogomez.bookaf.domain.risk;

import dev.pedrogomez.bookaf.domain.Fixtures;
import dev.pedrogomez.bookaf.domain.account.Account;
import dev.pedrogomez.bookaf.domain.account.Reservation;
import dev.pedrogomez.bookaf.domain.account.RiskProfile;
import dev.pedrogomez.bookaf.domain.order.Order;
import dev.pedrogomez.bookaf.domain.order.Side;
import dev.pedrogomez.bookaf.domain.order.TimeInForce;
import dev.pedrogomez.bookaf.domain.shared.Money;
import dev.pedrogomez.bookaf.domain.shared.OrderId;
import dev.pedrogomez.bookaf.domain.shared.Price;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;

import static dev.pedrogomez.bookaf.domain.Fixtures.ALICE;
import static dev.pedrogomez.bookaf.domain.Fixtures.BKAF;
import static dev.pedrogomez.bookaf.domain.Fixtures.BOB;
import static dev.pedrogomez.bookaf.domain.Fixtures.COLLAR;
import static dev.pedrogomez.bookaf.domain.Fixtures.FEE_RATE;
import static dev.pedrogomez.bookaf.domain.Fixtures.account;
import static dev.pedrogomez.bookaf.domain.Fixtures.demoRisk;
import static dev.pedrogomez.bookaf.domain.Fixtures.eur;
import static dev.pedrogomez.bookaf.domain.Fixtures.px;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PreTradeRiskPolicyTest {

    private static final Optional<Price> REF = Optional.of(px("100.00"));

    private final PreTradeRiskPolicy policy = new PreTradeRiskPolicy();
    private final Fixtures f = new Fixtures();

    private RiskDecision evaluate(Order order, Account account, Optional<Price> ref) {
        return policy.evaluate(order, account, ref, FEE_RATE, COLLAR);
    }

    private static RiskRejection reason(RiskDecision decision) {
        assertThat(decision).isInstanceOf(RiskDecision.Rejected.class);
        RiskDecision.Rejected rejected = (RiskDecision.Rejected) decision;
        assertThat(rejected.detail()).isNotBlank();
        return rejected.reason();
    }

    private static Reservation approved(RiskDecision decision) {
        assertThat(decision).isInstanceOf(RiskDecision.Approved.class);
        return ((RiskDecision.Approved) decision).reservation();
    }

    private static RiskProfile profile(String maxExposure, String fatFinger) {
        return new RiskProfile(eur(maxExposure), Optional.ofNullable(fatFinger).map(BigDecimal::new), false);
    }

    @Test
    void marketSinReferenciaEsLoPrimeroQueSeComprueba() {
        Account pobre = account(ALICE, "0.00", 0, profile("0.00", "0.05"));
        assertThat(reason(evaluate(f.market(ALICE, Side.BUY, 10), pobre, Optional.empty())))
                .isEqualTo(RiskRejection.NO_REFERENCE_PRICE);
    }

    @Test
    void fatFingerConUmbralInclusivo() {
        Account rica = account(ALICE, "1000000.00", 0, demoRisk());
        assertThat(approved(evaluate(f.buy("105.00", 1), rica, REF))).isNotNull();
        assertThat(approved(evaluate(f.buy("95.00", 1), rica, REF))).isNotNull();
        assertThat(reason(evaluate(f.buy("105.01", 1), rica, REF))).isEqualTo(RiskRejection.FAT_FINGER);
        assertThat(reason(evaluate(f.buy("94.99", 1), rica, REF))).isEqualTo(RiskRejection.FAT_FINGER);
    }

    @Test
    void fatFingerVaAntesQueExposicionYPoderDeCompra() {
        Account pobre = account(ALICE, "0.00", 0, profile("0.00", "0.05"));
        assertThat(reason(evaluate(f.buy("120.00", 1), pobre, REF))).isEqualTo(RiskRejection.FAT_FINGER);
    }

    @Test
    void fatFingerNoAplicaAMarketNiSinReferenciaNiSinUmbral() {
        Account rica = account(ALICE, "1000000.00", 0, demoRisk());
        assertThat(approved(evaluate(f.buy("150.00", 1), rica, Optional.empty()))).isNotNull();
        assertThat(approved(evaluate(f.market(ALICE, Side.BUY, 1), rica, REF))).isNotNull();
        Account sinUmbral = account(ALICE, "1000000.00", 0, profile("250000.00", null));
        assertThat(approved(evaluate(f.buy("150.00", 1), sinUmbral, REF))).isNotNull();
    }

    @Test
    void exposicionCuentaLasReservasAbiertasYElLimiteEsInclusivo() {
        Account cuenta = account(ALICE, "100000.00", 0, profile("1000.00", null));
        cuenta.reserve(new Reservation(OrderId.of("O-X"), Money.ZERO, BKAF, 0, eur("600.00")));
        assertThat(reason(evaluate(f.buy("100.00", 5), cuenta, REF))).isEqualTo(RiskRejection.EXPOSURE_LIMIT);
        assertThat(approved(evaluate(f.buy("100.00", 4), cuenta, REF)).exposure()).isEqualTo(eur("400.00"));
    }

    @Test
    void exposicionVaAntesQuePoderDeCompraYTenencia() {
        Account pobre = account(ALICE, "0.00", 0, profile("10.00", null));
        assertThat(reason(evaluate(f.buy("100.00", 1), pobre, REF))).isEqualTo(RiskRejection.EXPOSURE_LIMIT);
        assertThat(reason(evaluate(f.limit(ALICE, Side.SELL, "100.00", 1, TimeInForce.GTC), pobre, REF)))
                .isEqualTo(RiskRejection.EXPOSURE_LIMIT);
    }

    @Test
    void poderDeCompraExigeNocionalMasComisionMaxima() {
        // 100 × 10 = 1000,00; comisión máx. 0,50.
        Account justa = account(ALICE, "1000.50", 0, demoRisk());
        Reservation r = approved(evaluate(f.buy("100.00", 10), justa, REF));
        assertThat(r.cash()).isEqualTo(eur("1000.50"));
        assertThat(r.shares()).isZero();
        assertThat(r.exposure()).isEqualTo(eur("1000.00"));

        Account corta = account(ALICE, "1000.49", 0, demoRisk());
        assertThat(reason(evaluate(f.buy("100.00", 10), corta, REF))).isEqualTo(RiskRejection.INSUFFICIENT_BUYING_POWER);
    }

    @Test
    void poderDeCompraDescuentaLasReservasDeEfectivo() {
        Account cuenta = account(ALICE, "2000.00", 0, demoRisk());
        cuenta.reserve(new Reservation(OrderId.of("O-X"), eur("1000.00"), BKAF, 0, Money.ZERO));
        assertThat(reason(evaluate(f.buy("100.00", 10), cuenta, REF))).isEqualTo(RiskRejection.INSUFFICIENT_BUYING_POWER);
    }

    @Test
    void tenenciaDescuentaTitulosReservados() {
        Account cuenta = account(BOB, "0.00", 10, demoRisk());
        cuenta.reserve(new Reservation(OrderId.of("O-X"), Money.ZERO, BKAF, 4, Money.ZERO));
        assertThat(reason(evaluate(f.sell("100.00", 7), cuenta, REF))).isEqualTo(RiskRejection.INSUFFICIENT_SHARES);
        Reservation r = approved(evaluate(f.sell("100.00", 6), cuenta, REF));
        assertThat(r.shares()).isEqualTo(6);
        assertThat(r.cash()).isEqualTo(Money.ZERO);
        assertThat(r.exposure()).isEqualTo(eur("600.00"));
    }

    @Test
    void marketValoraConCollarYRedondeaHaciaArriba() {
        Account rica = account(ALICE, "1000000.00", 0, demoRisk());
        // 100 × 1,10 × 3 = 330,00; comisión máx. 0,165 → 0,17
        Reservation r = approved(evaluate(f.market(ALICE, Side.BUY, 3), rica, REF));
        assertThat(r.exposure()).isEqualTo(eur("330.00"));
        assertThat(r.cash()).isEqualTo(eur("330.17"));
        // 42,51 × 1,10 = 46,761 → 46,77 (CEILING)
        assertThat(PreTradeRiskPolicy.notional(f.market(ALICE, Side.BUY, 1), Fixtures.q(1),
                Optional.of(px("42.51")), COLLAR)).isEqualTo(eur("46.77"));
        assertThat(PreTradeRiskPolicy.maxFee(eur("10.00"), FEE_RATE)).isEqualTo(eur("0.01"));
    }

    @Test
    void marketSellExigeTenenciaYNoEfectivo() {
        Account cuenta = account(BOB, "0.00", 3, demoRisk());
        assertThat(approved(evaluate(f.market(BOB, Side.SELL, 3), cuenta, REF)).shares()).isEqualTo(3);
        assertThat(reason(evaluate(f.market(BOB, Side.SELL, 4), cuenta, REF))).isEqualTo(RiskRejection.INSUFFICIENT_SHARES);
    }

    @Test
    void cuentaAjenaEsUnErrorDeProgramacion() {
        Account bob = account(BOB, "0.00", 0, demoRisk());
        assertThatThrownBy(() -> evaluate(f.buy("100.00", 1), bob, REF)).isInstanceOf(IllegalArgumentException.class);
    }
}
