package dev.pedrogomez.bookaf.domain.book;

import dev.pedrogomez.bookaf.domain.Fixtures;
import dev.pedrogomez.bookaf.domain.breaker.MarketStatus;
import dev.pedrogomez.bookaf.domain.order.CancelReason;
import dev.pedrogomez.bookaf.domain.order.InvalidOrderException;
import dev.pedrogomez.bookaf.domain.order.Order;
import dev.pedrogomez.bookaf.domain.order.OrderNotFoundException;
import dev.pedrogomez.bookaf.domain.order.OrderStatus;
import dev.pedrogomez.bookaf.domain.order.Side;
import dev.pedrogomez.bookaf.domain.order.TimeInForce;
import dev.pedrogomez.bookaf.domain.shared.Money;
import dev.pedrogomez.bookaf.domain.shared.OrderId;
import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Quantity;
import dev.pedrogomez.bookaf.domain.shared.Ticker;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static dev.pedrogomez.bookaf.domain.Fixtures.ALICE;
import static dev.pedrogomez.bookaf.domain.Fixtures.BKAF;
import static dev.pedrogomez.bookaf.domain.Fixtures.BOB;
import static dev.pedrogomez.bookaf.domain.Fixtures.CAROL;
import static dev.pedrogomez.bookaf.domain.Fixtures.T0;
import static dev.pedrogomez.bookaf.domain.Fixtures.px;
import static dev.pedrogomez.bookaf.domain.Fixtures.q;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

class OrderBookTest {

    private final Fixtures f = new Fixtures();
    private final OrderBook book = OrderBook.opening(BKAF, px("100.00"));

    private MatchResult submit(Order order) {
        return book.submit(order, T0);
    }

    @Nested
    class Limit {

        @Test
        void sinCruceDescansaEnElLibro() {
            MatchResult r = submit(f.buy("99.00", 10));
            assertThat(r.trades()).isEmpty();
            assertThat(r.incoming().status()).isEqualTo(OrderStatus.NEW);
            assertThat(book.bestBid()).contains(px("99.00"));
            assertThat(book.bestAsk()).isEmpty();
            assertThat(book.openOrders()).containsExactly(r.incoming());
        }

        @Test
        void casaAlPrecioDelMakerYVaciaElLibro() {
            Order maker = f.sell("100.00", 10);
            submit(maker);
            MatchResult r = submit(f.buy("101.00", 10));

            assertThat(r.trades()).singleElement().satisfies(t -> {
                assertThat(t.price()).isEqualTo(px("100.00"));
                assertThat(t.quantity()).isEqualTo(q(10));
                assertThat(t.buyAccount()).isEqualTo(ALICE);
                assertThat(t.sellAccount()).isEqualTo(BOB);
                assertThat(t.sellOrderId()).isEqualTo(maker.id());
                assertThat(t.aggressor()).isEqualTo(Side.BUY);
                assertThat(t.executedAt()).isEqualTo(T0);
            });
            assertThat(r.incoming().status()).isEqualTo(OrderStatus.FILLED);
            assertThat(r.touchedMakers()).singleElement().extracting(Order::status).isEqualTo(OrderStatus.FILLED);
            assertThat(book.openOrders()).isEmpty();
            assertThat(book.lastPrice()).contains(px("100.00"));
            assertThat(book.find(maker.id())).get().extracting(Order::status).isEqualTo(OrderStatus.FILLED);
        }

        @Test
        void vendedorAgresorTambienEjecutaAlPrecioDelMaker() {
            submit(f.buy("100.50", 5));
            MatchResult r = submit(f.limit(BOB, Side.SELL, "99.00", 5, TimeInForce.GTC));
            assertThat(r.trades()).singleElement().satisfies(t -> {
                assertThat(t.price()).isEqualTo(px("100.50"));
                assertThat(t.aggressor()).isEqualTo(Side.SELL);
            });
        }

        @Test
        void ejecucionParcialDejaElRestoEnReposo() {
            submit(f.sell("100.00", 5));
            MatchResult r = submit(f.buy("100.00", 8));
            assertThat(r.trades()).extracting(Trade::quantity).containsExactly(q(5));
            assertThat(r.incoming().status()).isEqualTo(OrderStatus.PARTIALLY_FILLED);
            assertThat(book.bestBid()).contains(px("100.00"));
            assertThat(book.bestAsk()).isEmpty();
            assertThat(book.snapshot(10, T0).bids()).containsExactly(new Level(px("100.00"), q(3), 1));
        }

        @Test
        void losIdsDeTradeVienenDelProveedor() {
            submit(f.sell("100.00", 1));
            submit(f.sell("100.00", 1));
            MatchResult r = book.submit(f.buy("100.00", 2), T0, new java.util.function.LongSupplier() {
                long next = 41;
                @Override
                public long getAsLong() {
                    return ++next;
                }
            });
            assertThat(r.trades()).extracting(t -> t.id().value(), Trade::sequence)
                    .containsExactly(tuple("T-42", 42L), tuple("T-43", 43L));
        }
    }

    @Nested
    class PrioridadPrecioTiempo {

        @Test
        void fifoDentroDelNivel() {
            Order primero = f.sell("100.00", 5);
            Order segundo = f.limit(CAROL, Side.SELL, "100.00", 5, TimeInForce.GTC);
            submit(primero);
            submit(segundo);
            MatchResult r = submit(f.buy("100.00", 7));
            assertThat(r.trades()).extracting(Trade::sellOrderId, Trade::quantity)
                    .containsExactly(tuple(primero.id(), q(5)), tuple(segundo.id(), q(2)));
            assertThat(segundo.remaining()).isEqualTo(q(3));
            assertThat(book.openOrders()).containsExactly(segundo);
        }

        @Test
        void mejorPrecioPrimeroAunqueLlegueDespues() {
            submit(f.sell("101.00", 5));
            submit(f.sell("100.00", 5));
            MatchResult r = submit(f.buy("101.00", 6));
            assertThat(r.trades()).extracting(Trade::price, Trade::quantity)
                    .containsExactly(tuple(px("100.00"), q(5)), tuple(px("101.00"), q(1)));
        }

        @Test
        void bidsDeMayorAMenor() {
            submit(f.buy("99.00", 1));
            submit(f.buy("100.00", 1));
            submit(f.buy("98.00", 1));
            MatchResult r = submit(f.limit(BOB, Side.SELL, "98.00", 3, TimeInForce.GTC));
            assertThat(r.trades()).extracting(Trade::price)
                    .containsExactly(px("100.00"), px("99.00"), px("98.00"));
        }

        @Test
        void elMakerParcialSigueEnCabezaDeSuNivel() {
            Order maker = f.sell("100.00", 10);
            Order detras = f.limit(CAROL, Side.SELL, "100.00", 10, TimeInForce.GTC);
            submit(maker);
            submit(detras);
            MatchResult r = submit(f.buy("100.00", 4));
            assertThat(r.touchedMakers()).containsExactly(maker);
            assertThat(maker.status()).isEqualTo(OrderStatus.PARTIALLY_FILLED);
            MatchResult r2 = submit(f.buy("100.00", 7));
            assertThat(r2.trades()).extracting(Trade::sellOrderId, Trade::quantity)
                    .containsExactly(tuple(maker.id(), q(6)), tuple(detras.id(), q(1)));
        }
    }

    @Nested
    class Market {

        @Test
        void barreVariosNiveles() {
            submit(f.sell("100.00", 2));
            submit(f.sell("101.00", 3));
            submit(f.sell("102.00", 4));
            MatchResult r = submit(f.market(ALICE, Side.BUY, 6));
            assertThat(r.trades()).extracting(Trade::price, Trade::quantity).containsExactly(
                    tuple(px("100.00"), q(2)), tuple(px("101.00"), q(3)), tuple(px("102.00"), q(1)));
            assertThat(r.incoming().status()).isEqualTo(OrderStatus.FILLED);
            assertThat(book.bestAsk()).contains(px("102.00"));
        }

        @Test
        void elRestoSinLiquidezSeCancelaYNuncaDescansa() {
            submit(f.sell("100.00", 2));
            submit(f.sell("101.00", 3));
            MatchResult r = submit(f.market(ALICE, Side.BUY, 20));
            assertThat(r.incoming().filled()).isEqualTo(q(5));
            assertThat(r.incoming().status()).isEqualTo(OrderStatus.CANCELLED);
            assertThat(r.incoming().cancelReason()).contains(CancelReason.MARKET_NO_LIQUIDITY);
            assertThat(book.openOrders()).isEmpty();
        }

        @Test
        void conLibroVacioSeCancelaSinTrades() {
            MatchResult r = submit(f.market(ALICE, Side.SELL, 1));
            assertThat(r.trades()).isEmpty();
            assertThat(r.incoming().cancelReason()).contains(CancelReason.MARKET_NO_LIQUIDITY);
        }
    }

    @Nested
    class Ioc {

        @Test
        void casaLoQuePuedeYCancelaElResto() {
            submit(f.sell("100.00", 3));
            submit(f.sell("100.50", 3));
            MatchResult r = submit(f.limit(ALICE, Side.BUY, "100.00", 5, TimeInForce.IOC));
            assertThat(r.trades()).extracting(Trade::quantity).containsExactly(q(3));
            assertThat(r.incoming().status()).isEqualTo(OrderStatus.CANCELLED);
            assertThat(r.incoming().cancelReason()).contains(CancelReason.IOC_REMAINDER);
            assertThat(r.incoming().filled()).isEqualTo(q(3));
            assertThat(book.bestBid()).isEmpty();
            assertThat(book.bestAsk()).contains(px("100.50"));
        }

        @Test
        void sinCruceSeCancelaEntera() {
            MatchResult r = submit(f.limit(ALICE, Side.BUY, "99.00", 5, TimeInForce.IOC));
            assertThat(r.trades()).isEmpty();
            assertThat(r.incoming().cancelReason()).contains(CancelReason.IOC_REMAINDER);
            assertThat(book.openOrders()).isEmpty();
        }
    }

    @Nested
    class Fok {

        @Test
        void sinLiquidezSuficienteNoHayTradesNiCambiosEnElLibro() {
            submit(f.sell("100.00", 3));
            submit(f.sell("101.00", 3));
            MatchResult r = submit(f.limit(ALICE, Side.BUY, "101.00", 7, TimeInForce.FOK));
            assertThat(r.trades()).isEmpty();
            assertThat(r.touchedMakers()).isEmpty();
            assertThat(r.incoming().status()).isEqualTo(OrderStatus.CANCELLED);
            assertThat(r.incoming().cancelReason()).contains(CancelReason.FOK_INSUFFICIENT_LIQUIDITY);
            assertThat(r.incoming().filled()).isEqualTo(Quantity.zero());
            assertThat(book.snapshot(10, T0).asks()).containsExactly(
                    new Level(px("100.00"), q(3), 1), new Level(px("101.00"), q(3), 1));
            assertThat(book.lastPrice()).contains(px("100.00"));
        }

        @Test
        void laLiquidezSoloCuentaDentroDelLimite() {
            submit(f.sell("100.00", 3));
            submit(f.sell("101.00", 3));
            MatchResult r = submit(f.limit(ALICE, Side.BUY, "100.00", 4, TimeInForce.FOK));
            assertThat(r.trades()).isEmpty();
            assertThat(r.incoming().cancelReason()).contains(CancelReason.FOK_INSUFFICIENT_LIQUIDITY);
        }

        @Test
        void conLiquidezExactaSeEjecutaEntera() {
            submit(f.sell("100.00", 3));
            submit(f.sell("101.00", 3));
            MatchResult r = submit(f.limit(ALICE, Side.BUY, "101.00", 6, TimeInForce.FOK));
            assertThat(r.trades()).hasSize(2);
            assertThat(r.incoming().status()).isEqualTo(OrderStatus.FILLED);
            assertThat(book.openOrders()).isEmpty();
        }

        @Test
        void marketFokTodoONada() {
            submit(f.buy("100.00", 2));
            MatchResult r = submit(f.market(BOB, Side.SELL, 3, TimeInForce.FOK));
            assertThat(r.trades()).isEmpty();
            assertThat(r.incoming().cancelReason()).contains(CancelReason.FOK_INSUFFICIENT_LIQUIDITY);
            assertThat(book.bestBid()).contains(px("100.00"));
        }

        @Test
        void laLiquidezFueraDeBandaNoCuenta() {
            submit(f.sell("110.00", 3));
            submit(f.sell("110.01", 3));
            MatchResult r = submit(f.limit(ALICE, Side.BUY, "111.00", 6, TimeInForce.FOK));
            assertThat(r.trades()).isEmpty();
            assertThat(r.haltTriggered()).isFalse();
            assertThat(r.incoming().cancelReason()).contains(CancelReason.FOK_INSUFFICIENT_LIQUIDITY);
        }
    }

    @Nested
    class Cancelacion {

        @Test
        void cancelaUnaOrdenEnReposo() {
            Order a = f.buy("99.00", 10);
            Order b = f.limit(CAROL, Side.BUY, "99.00", 4, TimeInForce.GTC);
            submit(a);
            submit(b);
            Order cancelled = book.cancel(a.id(), T0);
            assertThat(cancelled.status()).isEqualTo(OrderStatus.CANCELLED);
            assertThat(cancelled.cancelReason()).contains(CancelReason.USER);
            assertThat(book.openOrders()).containsExactly(b);
            assertThat(book.find(a.id())).contains(a);
            book.cancel(b.id(), T0);
            assertThat(book.bestBid()).isEmpty();
            assertThat(book.snapshot(10, T0).bids()).isEmpty();
        }

        @Test
        void desconocidaOYaCanceladaLanzaNotFound() {
            Order a = f.buy("99.00", 10);
            submit(a);
            book.cancel(a.id(), T0);
            assertThatThrownBy(() -> book.cancel(a.id(), T0)).isInstanceOf(OrderNotFoundException.class)
                    .extracting("code").isEqualTo("ORDER_NOT_FOUND");
            assertThatThrownBy(() -> book.cancel(OrderId.of("O-999"), T0)).isInstanceOf(OrderNotFoundException.class);
        }

        @Test
        void unaOrdenEjecutadaYaNoSePuedeCancelar() {
            Order maker = f.sell("100.00", 1);
            submit(maker);
            submit(f.buy("100.00", 1));
            assertThatThrownBy(() -> book.cancel(maker.id(), T0)).isInstanceOf(OrderNotFoundException.class);
        }
    }

    @Nested
    class BandaYHalt {

        private void escaleraDeBids() {
            for (int p = 100; p >= 85; p--) {
                submit(f.limit(CAROL, Side.BUY, p + ".00", 10, TimeInForce.GTC));
            }
        }

        @Test
        void laBandaDetieneElBarridoYCancelaElRestoAunqueSeaGtc() {
            escaleraDeBids();
            MatchResult r = submit(f.limit(BOB, Side.SELL, "80.00", 500, TimeInForce.GTC));
            assertThat(r.trades()).hasSize(11);
            assertThat(r.trades().getLast().price()).isEqualTo(px("90.00"));
            assertThat(r.haltTriggered()).isTrue();
            assertThat(r.incoming().status()).isEqualTo(OrderStatus.CANCELLED);
            assertThat(r.incoming().cancelReason()).contains(CancelReason.PRICE_BAND);
            assertThat(book.bestAsk()).isEmpty();
            assertThat(book.bestBid()).contains(px("89.00"));
            assertThat(book.status(T0)).isEqualTo(MarketStatus.HALTED);
            assertThat(book.breaker().haltedUntil()).contains(T0.plusSeconds(15));
        }

        @Test
        void haltedRechazaSinEfectos() {
            escaleraDeBids();
            submit(f.limit(BOB, Side.SELL, "80.00", 500, TimeInForce.IOC));
            BookSnapshot before = book.snapshot(50, T0);
            Order nueva = f.market(ALICE, Side.SELL, 1);

            assertThatThrownBy(() -> book.submit(nueva, T0.plusSeconds(14)))
                    .isInstanceOf(MarketHaltedException.class)
                    .extracting("code").isEqualTo("MARKET_HALTED");
            assertThat(nueva.status()).isEqualTo(OrderStatus.NEW);
            assertThat(book.snapshot(50, T0)).isEqualTo(before);
            assertThat(book.find(nueva.id())).isEmpty();
        }

        @Test
        void reanudaAlVencerElCooldownConReferenciaEnElUltimoPrecio() {
            escaleraDeBids();
            submit(f.limit(BOB, Side.SELL, "80.00", 500, TimeInForce.IOC));
            assertThat(book.status(T0.plus(Duration.ofSeconds(15)))).isEqualTo(MarketStatus.OPEN);
            assertThat(book.breaker().band(T0.plusSeconds(15)))
                    .isEqualTo(dev.pedrogomez.bookaf.domain.breaker.PriceBand.of(px("81.00"), px("99.00")));
            MatchResult r = book.submit(f.limit(BOB, Side.SELL, "89.00", 5, TimeInForce.GTC), T0.plusSeconds(15));
            assertThat(r.trades()).extracting(Trade::price).containsExactly(px("89.00"));
        }

        @Test
        void laReferenciaSeAnclaEnElLastPriceYNoSeArrastra() {
            // La banda inicial es [90, 110]: casar a 95 no la mueve dentro de la ventana.
            submit(f.sell("95.00", 1));
            submit(f.buy("95.00", 1));
            assertThat(book.breaker().band(T0)).isEqualTo(
                    dev.pedrogomez.bookaf.domain.breaker.PriceBand.of(px("90.00"), px("110.00")));
        }
    }

    @Nested
    class Validaciones {

        @Test
        void rechazaOrdenesDuplicadasNoNuevasODeOtroTicker() {
            Order a = f.buy("99.00", 1);
            submit(a);
            assertThatThrownBy(() -> submit(a)).isInstanceOf(InvalidOrderException.class);
            Order cancelada = f.buy("98.00", 1);
            cancelada.cancel(CancelReason.USER);
            assertThatThrownBy(() -> submit(cancelada)).isInstanceOf(InvalidOrderException.class);
            Order otra = Order.limit(OrderId.of("X-1"), ALICE, Ticker.of("NOVA"), Side.BUY, px("1.00"), q(1),
                    TimeInForce.GTC, 1, T0);
            assertThatThrownBy(() -> submit(otra)).isInstanceOf(InvalidOrderException.class);
        }

        @Test
        void snapshotAgregaNivelesConProfundidadYSpread() {
            submit(f.buy("99.00", 2));
            submit(f.limit(CAROL, Side.BUY, "99.00", 3, TimeInForce.GTC));
            submit(f.buy("98.00", 1));
            submit(f.sell("101.50", 4));
            BookSnapshot s = book.snapshot(1, T0);
            assertThat(s.bids()).containsExactly(new Level(px("99.00"), q(5), 2));
            assertThat(s.asks()).containsExactly(new Level(px("101.50"), q(4), 1));
            assertThat(s.spread()).contains(Money.of("2.50"));
            assertThat(s.status()).isEqualTo(MarketStatus.OPEN);
            assertThat(s.lastPrice()).contains(px("100.00"));
            assertThat(book.mid()).contains(Price.of("100.25"));
        }

        @Test
        void restoreRespetaLaSecuenciaYNoCruza() {
            OrderBook rebuilt = new OrderBook(BKAF);
            Order tarde = f.buy("99.00", 1);
            Order pronto = Order.limit(OrderId.of("O-0"), CAROL, BKAF, Side.BUY, px("99.00"), q(1), TimeInForce.GTC, 0, T0);
            rebuilt.restore(tarde);
            rebuilt.restore(pronto);
            assertThat(rebuilt.openOrders()).containsExactly(pronto, tarde);
            assertThatThrownBy(() -> rebuilt.restore(f.sell("98.00", 1))).isInstanceOf(InvalidOrderException.class);
        }

        @Test
        void copiaProfundaIndependiente() {
            Order a = f.buy("99.00", 5);
            submit(a);
            OrderBook copia = book.copy();
            copia.submit(f.sell("99.00", 5), T0);
            assertThat(copia.bestBid()).isEmpty();
            assertThat(book.bestBid()).contains(px("99.00"));
            assertThat(a.remaining()).isEqualTo(q(5));
        }
    }
}
