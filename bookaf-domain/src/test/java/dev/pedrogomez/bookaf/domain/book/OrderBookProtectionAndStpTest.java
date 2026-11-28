package dev.pedrogomez.bookaf.domain.book;

import dev.pedrogomez.bookaf.domain.Fixtures;
import dev.pedrogomez.bookaf.domain.account.Reservation;
import dev.pedrogomez.bookaf.domain.order.CancelReason;
import dev.pedrogomez.bookaf.domain.order.InvalidOrderException;
import dev.pedrogomez.bookaf.domain.order.Order;
import dev.pedrogomez.bookaf.domain.order.OrderStatus;
import dev.pedrogomez.bookaf.domain.order.OrderType;
import dev.pedrogomez.bookaf.domain.order.Side;
import dev.pedrogomez.bookaf.domain.order.TimeInForce;
import dev.pedrogomez.bookaf.domain.risk.PreTradeRiskPolicy;
import dev.pedrogomez.bookaf.domain.shared.OrderId;
import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Quantity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static dev.pedrogomez.bookaf.domain.Fixtures.ALICE;
import static dev.pedrogomez.bookaf.domain.Fixtures.BKAF;
import static dev.pedrogomez.bookaf.domain.Fixtures.BOB;
import static dev.pedrogomez.bookaf.domain.Fixtures.CAROL;
import static dev.pedrogomez.bookaf.domain.Fixtures.COLLAR;
import static dev.pedrogomez.bookaf.domain.Fixtures.FEE_RATE;
import static dev.pedrogomez.bookaf.domain.Fixtures.T0;
import static dev.pedrogomez.bookaf.domain.Fixtures.eur;
import static dev.pedrogomez.bookaf.domain.Fixtures.px;
import static dev.pedrogomez.bookaf.domain.Fixtures.q;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderBookProtectionAndStpTest {

    private Fixtures f;
    private OrderBook book;

    @BeforeEach
    void setUp() {
        f = new Fixtures();
        book = OrderBook.opening(BKAF, px("100.00"));
    }

    private Order protectedMarket(Side side, long qty, TimeInForce tif, String protection) {
        long s = f.nextSeq();
        return Order.market(OrderId.next(s), ALICE, BKAF, side, q(qty), tif, Optional.of(px(protection)), s, T0);
    }

    @Nested
    @DisplayName("MARKET con precio de protección")
    class Protection {

        @Test
        @DisplayName("el precio de protección es ref·(1±collar): BUY hacia abajo y SELL hacia arriba al tick")
        void protectionRounding() {
            assertThat(PreTradeRiskPolicy.protectionPrice(Side.BUY, px("91.01"), COLLAR)).isEqualTo(px("100.11")); // 100,111
            assertThat(PreTradeRiskPolicy.protectionPrice(Side.SELL, px("91.01"), COLLAR)).isEqualTo(px("81.91")); // 81,909
        }

        @Test
        @DisplayName("una BUY no casa por encima de su protección y el resto se cancela con MARKET_PROTECTION")
        void buyStopsAtProtection() {
            book.submit(f.sell("100.00", 5), T0);
            book.submit(f.sell("100.10", 5), T0);
            book.submit(f.sell("100.11", 5), T0);

            MatchResult r = book.submit(protectedMarket(Side.BUY, 20, TimeInForce.IOC, "100.10"), T0);

            assertThat(r.trades()).extracting(Trade::price).containsExactly(px("100.00"), px("100.10"));
            assertThat(r.incoming().filled()).isEqualTo(q(10));
            assertThat(r.incoming().cancelReason()).contains(CancelReason.MARKET_PROTECTION);
            assertThat(book.bestAsk()).contains(px("100.11"));
            assertThat(r.haltTriggered()).isFalse();
        }

        @Test
        @DisplayName("una SELL no casa por debajo de su protección")
        void sellStopsAtProtection() {
            book.submit(f.buy("99.00", 5), T0);
            book.submit(f.buy("95.00", 5), T0);

            long s = f.nextSeq();
            Order sell = Order.market(OrderId.next(s), BOB, BKAF, Side.SELL, q(10), TimeInForce.IOC,
                    Optional.of(px("96.00")), s, T0);
            MatchResult r = book.submit(sell, T0);

            assertThat(r.trades()).singleElement().extracting(Trade::price).isEqualTo(px("99.00"));
            assertThat(r.incoming().cancelReason()).contains(CancelReason.MARKET_PROTECTION);
        }

        @Test
        @DisplayName("si se acaba el libro antes de la protección, el motivo sigue siendo MARKET_NO_LIQUIDITY")
        void emptyBookIsNoLiquidity() {
            book.submit(f.sell("100.00", 3), T0);
            MatchResult r = book.submit(protectedMarket(Side.BUY, 10, TimeInForce.IOC, "110.00"), T0);
            assertThat(r.incoming().filled()).isEqualTo(q(3));
            assertThat(r.incoming().cancelReason()).contains(CancelReason.MARKET_NO_LIQUIDITY);
        }

        @Test
        @DisplayName("una MARKET FOK solo cuenta la liquidez dentro de su protección")
        void fokRespectsProtection() {
            book.submit(f.sell("100.00", 5), T0);
            book.submit(f.sell("101.00", 5), T0);

            MatchResult r = book.submit(protectedMarket(Side.BUY, 10, TimeInForce.FOK, "100.50"), T0);

            assertThat(r.trades()).isEmpty();
            assertThat(r.incoming().cancelReason()).contains(CancelReason.FOK_INSUFFICIENT_LIQUIDITY);
            assertThat(book.openOrders()).hasSize(2);
        }

        @Test
        @DisplayName("la reserva de una MARKET BUY protegida es protección × q + comisión máxima")
        void reservationUsesProtection() {
            Order market = protectedMarket(Side.BUY, 10, TimeInForce.IOC, "100.10");
            Reservation r = new PreTradeRiskPolicy().reservationFor(market, q(10), Optional.of(px("91.00")), FEE_RATE, COLLAR);
            assertThat(r.exposure()).isEqualTo(eur("1001.00"));
            assertThat(r.cash()).isEqualTo(eur("1001.51")); // + CEILING(0,5005)
        }

        @Test
        @DisplayName("una LIMIT no admite precio de protección")
        void limitRejectsProtection() {
            assertThatThrownBy(() -> Order.rehydrate(OrderId.of("O-9"), ALICE, BKAF, Side.BUY, OrderType.LIMIT,
                    TimeInForce.GTC, Optional.of(px("100.00")), Optional.of(px("101.00")), q(1), Quantity.zero(),
                    OrderStatus.NEW, Optional.empty(), 9, T0))
                    .isInstanceOf(InvalidOrderException.class);
        }

        @Test
        @DisplayName("la protección sobrevive a copy y rehydrate")
        void protectionIsKept() {
            Order market = protectedMarket(Side.BUY, 1, TimeInForce.IOC, "100.10");
            assertThat(market.copy().protectionPrice()).contains(px("100.10"));
            assertThat(f.market(ALICE, Side.BUY, 1).protectionPrice()).isEmpty();
        }
    }

    @Nested
    @DisplayName("prevención de auto-cruce (STP)")
    class SelfTradePrevention {

        @Test
        @DisplayName("la orden en reposo de la misma cuenta se cancela y el casado sigue con el siguiente maker")
        void cancelsRestingAndContinues() {
            Order own = book.submit(f.limit(ALICE, Side.SELL, "100.00", 5, TimeInForce.GTC), T0).incoming();
            Order other = book.submit(f.limit(BOB, Side.SELL, "100.00", 5, TimeInForce.GTC), T0).incoming();
            Order further = book.submit(f.limit(CAROL, Side.SELL, "100.20", 5, TimeInForce.GTC), T0).incoming();

            MatchResult r = book.submit(f.limit(ALICE, Side.BUY, "100.20", 8, TimeInForce.GTC), T0);

            assertThat(r.selfTradeCancelled()).containsExactly(own);
            assertThat(own.status()).isEqualTo(OrderStatus.CANCELLED);
            assertThat(own.cancelReason()).contains(CancelReason.SELF_TRADE_PREVENTION);
            assertThat(own.filled().isZero()).isTrue();
            assertThat(r.trades()).extracting(Trade::sellAccount).containsExactly(BOB, CAROL);
            assertThat(r.touchedMakers()).containsExactly(other, further);
            assertThat(r.trades()).noneMatch(t -> t.buyAccount().equals(t.sellAccount()));
            assertThat(book.find(own.id())).contains(own);
            assertThat(book.openOrders()).doesNotContain(own);
        }

        @Test
        @DisplayName("si solo hay liquidez propia, la agresora GTC descansa y el libro no queda cruzado")
        void onlyOwnLiquidity() {
            book.submit(f.limit(ALICE, Side.SELL, "100.00", 5, TimeInForce.GTC), T0);

            MatchResult r = book.submit(f.limit(ALICE, Side.BUY, "100.00", 5, TimeInForce.GTC), T0);

            assertThat(r.trades()).isEmpty();
            assertThat(r.selfTradeCancelled()).hasSize(1);
            assertThat(book.bestAsk()).isEmpty();
            assertThat(book.bestBid()).contains(px("100.00"));
        }

        @Test
        @DisplayName("las órdenes propias que no cruzan no se tocan")
        void nonCrossingOwnOrdersStay() {
            Order own = book.submit(f.limit(ALICE, Side.SELL, "101.00", 5, TimeInForce.GTC), T0).incoming();
            book.submit(f.sell("100.00", 5), T0);

            MatchResult r = book.submit(f.limit(ALICE, Side.BUY, "100.50", 5, TimeInForce.GTC), T0);

            assertThat(r.selfTradeCancelled()).isEmpty();
            assertThat(own.isActive()).isTrue();
            assertThat(r.trades()).hasSize(1);
        }

        @Test
        @DisplayName("en una FOK la liquidez propia no cuenta y, si falta, no se cancela nada")
        void fokIgnoresOwnLiquidity() {
            Order own = book.submit(f.limit(ALICE, Side.SELL, "100.00", 5, TimeInForce.GTC), T0).incoming();
            book.submit(f.sell("100.00", 5), T0);

            MatchResult r = book.submit(f.limit(ALICE, Side.BUY, "100.00", 8, TimeInForce.FOK), T0);

            assertThat(r.trades()).isEmpty();
            assertThat(r.incoming().cancelReason()).contains(CancelReason.FOK_INSUFFICIENT_LIQUIDITY);
            assertThat(r.selfTradeCancelled()).isEmpty();
            assertThat(own.isActive()).isTrue();
        }

        @Test
        @DisplayName("una FOK con liquidez ajena suficiente casa entera y cancela la propia que encuentra")
        void fokFillsWithOthers() {
            Order own = book.submit(f.limit(ALICE, Side.SELL, "100.00", 5, TimeInForce.GTC), T0).incoming();
            book.submit(f.sell("100.00", 5), T0);

            MatchResult r = book.submit(f.limit(ALICE, Side.BUY, "100.00", 5, TimeInForce.FOK), T0);

            assertThat(r.incoming().status()).isEqualTo(OrderStatus.FILLED);
            assertThat(r.selfTradeCancelled()).containsExactly(own);
        }

        @Test
        @DisplayName("una MARKET también aplica STP")
        void marketAppliesStp() {
            book.submit(f.limit(ALICE, Side.SELL, "100.00", 5, TimeInForce.GTC), T0);
            book.submit(f.sell("100.05", 5), T0);

            MatchResult r = book.submit(protectedMarket(Side.BUY, 5, TimeInForce.IOC, "110.00"), T0);

            assertThat(r.selfTradeCancelled()).hasSize(1);
            assertThat(r.trades()).singleElement().extracting(Trade::price).isEqualTo(Price.of("100.05"));
        }
    }
}
