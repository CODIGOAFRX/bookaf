package dev.pedrogomez.bookaf.application.service;

import dev.pedrogomez.bookaf.application.fakes.FakeWorld;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderCommand;
import dev.pedrogomez.bookaf.application.port.in.SubmitOrderResult;
import dev.pedrogomez.bookaf.domain.account.Account;
import dev.pedrogomez.bookaf.domain.account.RiskProfile;
import dev.pedrogomez.bookaf.domain.ledger.SeedDeposits;
import dev.pedrogomez.bookaf.domain.order.CancelReason;
import dev.pedrogomez.bookaf.domain.order.OrderStatus;
import dev.pedrogomez.bookaf.domain.order.Side;
import dev.pedrogomez.bookaf.domain.order.TimeInForce;
import dev.pedrogomez.bookaf.domain.shared.AccountId;
import dev.pedrogomez.bookaf.domain.shared.Money;
import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Quantity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;

import static dev.pedrogomez.bookaf.application.service.DemoSeed.BKAF;
import static dev.pedrogomez.bookaf.application.service.DemoSeed.MM_1;
import static dev.pedrogomez.bookaf.application.service.DemoSeed.MM_2;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * La reserva aprobada por el riesgo debe cubrir siempre lo que la orden acaba gastando:
 * el efectivo disponible nunca puede quedar negativo.
 */
class ReservationCoverageTest {

    /** Cuenta con perfil DEMO (exposición 250 000, fat-finger 5 %) y un depósito exacto. */
    private static AccountId openAccount(FakeWorld world, String id, String cash) {
        AccountId accountId = AccountId.of(id);
        world.tx.inTransaction(() -> {
            Account account = new Account(accountId, "Prueba",
                    new RiskProfile(Money.of("250000.00"), Optional.of(new BigDecimal("0.05")), false));
            SeedDeposits.depositFor(accountId, Money.of(cash), Map.of(), DemoSeed.SYSTEM)
                    .ifPresent(draft -> world.ledger.append(draft).postings().forEach(account::apply));
            world.accounts.save(account);
            return null;
        });
        return accountId;
    }

    private static Account account(FakeWorld world, AccountId id) {
        return world.accounts.find(id).orElseThrow();
    }

    @Test
    @DisplayName("LIMIT BUY: la suma de comisiones FLOOR por trade no supera la comisión máxima CEILING reservada")
    void comisionPorTradeNoSuperaLaReservada() {
        FakeWorld world = FakeWorld.seeded();
        for (int i = 0; i < 3; i++) {
            world.orders.submit(SubmitOrderCommand.limit(MM_1, BKAF, Side.SELL, Quantity.of(11), Price.of("101.00"),
                    TimeInForce.GTC));
        }
        // Reserva: 101 × 33 = 3333,00 + CEILING(1,6665) = 1,67 → 3334,67
        AccountId buyer = openAccount(world, "TEST-1", "3334.67");

        SubmitOrderResult result = world.orders.submit(SubmitOrderCommand.limit(buyer, BKAF, Side.BUY,
                Quantity.of(33), Price.of("101.00"), TimeInForce.GTC));

        assertThat(result.order().status()).isEqualTo(OrderStatus.FILLED);
        assertThat(result.trades()).hasSize(3);
        assertThat(world.queries.integrity().ok()).isTrue();
        // Gasto real: 3 × (1111,00 + FLOOR(0,5555) = 0,55) = 3334,65
        assertThat(account(world, buyer).availableCash())
                .as("efectivo disponible tras gastar 3334,68 con una reserva de 3334,67")
                .isGreaterThanOrEqualTo(Money.ZERO);
    }

    @Test
    @DisplayName("LIMIT BUY parcial: gasto real + reserva recalculada del resto supera la reserva inicial")
    void ejecucionParcialNoDejaElDisponibleNegativo() {
        FakeWorld world = FakeWorld.seeded();
        world.orders.submit(SubmitOrderCommand.limit(MM_1, DemoSeed.NOVA, Side.SELL, Quantity.of(5), Price.of("42.50"),
                TimeInForce.GTC));
        // Reserva: 42,50 × 6 = 255,00 + CEILING(0,1275) = 0,13 → 255,13
        AccountId buyer = openAccount(world, "TEST-3", "255.13");

        SubmitOrderResult result = world.orders.submit(SubmitOrderCommand.limit(buyer, DemoSeed.NOVA, Side.BUY,
                Quantity.of(6), Price.of("42.50"), TimeInForce.GTC));

        assertThat(result.order().status()).isEqualTo(OrderStatus.PARTIALLY_FILLED);
        // Gasto: 212,50 + FLOOR(0,10625) = 0,10 → efectivo 42,53; reserva del resto: 42,50 + CEILING(0,02125) = 42,53
        assertThat(account(world, buyer).availableCash())
                .as("efectivo disponible tras la ejecución parcial")
                .isGreaterThanOrEqualTo(Money.ZERO);
    }

    @Test
    @DisplayName("MARKET BUY: el precio de protección (lastPrice·1,10) impide ejecutar más arriba de lo reservado")
    void marketBuyNoGastaMasDeLoReservado() {
        FakeWorld world = FakeWorld.seeded();
        // Trade a 91,00 entre creadores de mercado: lastPrice = 91; la referencia de la banda sigue en 100 → [90, 110].
        world.orders.submit(SubmitOrderCommand.limit(MM_1, BKAF, Side.BUY, Quantity.of(1), Price.of("91.00"), TimeInForce.GTC));
        world.orders.submit(SubmitOrderCommand.limit(MM_2, BKAF, Side.SELL, Quantity.of(1), Price.of("91.00"), TimeInForce.GTC));
        world.orders.submit(SubmitOrderCommand.limit(MM_1, BKAF, Side.SELL, Quantity.of(10), Price.of("105.00"), TimeInForce.GTC));
        // Protección: FLOOR(91 × 1,10) = 100,10 · reserva 1001,00 + CEILING(0,5005) = 0,51 → 1001,51
        AccountId buyer = openAccount(world, "TEST-2", "1001.51");

        SubmitOrderResult result = world.orders.submit(SubmitOrderCommand.market(buyer, BKAF, Side.BUY, Quantity.of(10)));

        // Regla de protección (decisión del orquestador): el ask a 105,00 queda por encima de 100,10 y no se toca.
        assertThat(result.trades()).isEmpty();
        assertThat(result.haltTriggered()).isFalse();
        assertThat(result.order().status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(result.order().cancelReason()).contains(CancelReason.MARKET_PROTECTION);
        assertThat(account(world, buyer).availableCash())
                .as("efectivo disponible tras una MARKET BUY protegida")
                .isEqualTo(Money.of("1001.51"));
        assertThat(account(world, buyer).reservations()).isEmpty();
    }
}
