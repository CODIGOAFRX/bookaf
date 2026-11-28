package dev.pedrogomez.bookaf.adapter.in.cli;

import dev.pedrogomez.bookaf.adapter.in.cli.HistoricalOrderCsvParser.CsvFormatException;
import dev.pedrogomez.bookaf.application.port.in.HistoricalOrder;
import dev.pedrogomez.bookaf.domain.order.OrderType;
import dev.pedrogomez.bookaf.domain.order.Side;
import dev.pedrogomez.bookaf.domain.order.TimeInForce;
import dev.pedrogomez.bookaf.domain.shared.AccountId;
import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Quantity;
import dev.pedrogomez.bookaf.domain.shared.Ticker;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.Reader;
import java.io.StringReader;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HistoricalOrderCsvParserTest {

    private final HistoricalOrderCsvParser parser = new HistoricalOrderCsvParser();

    private List<HistoricalOrder> parse(String csv) {
        return parser.parse(new StringReader(csv));
    }

    @Test
    @DisplayName("con cabecera: lee LIMIT con precio y MARKET sin precio con IOC implícito")
    void withHeader() {
        List<HistoricalOrder> orders = parse("""
                offset_ms,account,ticker,side,type,tif,quantity,price
                0,DEMO-1,BKAF,BUY,LIMIT,GTC,10,100.25
                150,demo-2,nova,sell,MARKET,,5,
                """);
        assertThat(orders).containsExactly(
                new HistoricalOrder(0, AccountId.of("DEMO-1"), Ticker.of("BKAF"), Side.BUY, OrderType.LIMIT,
                        TimeInForce.GTC, Quantity.of(10), Optional.of(Price.of("100.25"))),
                new HistoricalOrder(150, AccountId.of("DEMO-2"), Ticker.of("NOVA"), Side.SELL, OrderType.MARKET,
                        TimeInForce.IOC, Quantity.of(5), Optional.empty()));
    }

    @Test
    @DisplayName("sin cabecera, con BOM, comentarios, líneas vacías, espacios y CRLF")
    void withoutHeaderAndNoise() {
        List<HistoricalOrder> orders = parse("﻿# comentario\r\n\r\n 10 , DEMO-3 , ORBX , BUY , LIMIT ,  , 2 , 250.00 \r\n");
        assertThat(orders).singleElement().satisfies(o -> {
            assertThat(o.offsetMillis()).isEqualTo(10);
            assertThat(o.tif()).isEqualTo(TimeInForce.GTC);
            assertThat(o.limitPrice()).contains(Price.of("250.00"));
        });
    }

    @Test
    @DisplayName("los atajos IOC y FOK son LIMIT con ese TIF")
    void shortcuts() {
        List<HistoricalOrder> orders = parse("""
                0,DEMO-1,BKAF,BUY,IOC,,1,100.00
                1,DEMO-1,BKAF,SELL,FOK,FOK,1,100.00
                2,DEMO-1,BKAF,SELL,MARKET,FOK,1,
                """);
        assertThat(orders).extracting(HistoricalOrder::type)
                .containsExactly(OrderType.LIMIT, OrderType.LIMIT, OrderType.MARKET);
        assertThat(orders).extracting(HistoricalOrder::tif)
                .containsExactly(TimeInForce.IOC, TimeInForce.FOK, TimeInForce.FOK);
    }

    @ParameterizedTest(name = "{0} → {1}")
    @DisplayName("los errores indican la línea y el motivo en español")
    @CsvSource(delimiter = '|', value = {
            "0,DEMO-1,BKAF,BUY,LIMIT,GTC,10                 | se esperaban 8 columnas",
            "x,DEMO-1,BKAF,BUY,LIMIT,GTC,10,100.00          | no es un entero válido en offset_ms",
            "-5,DEMO-1,BKAF,BUY,LIMIT,GTC,10,100.00         | offset_ms no puede ser negativo",
            "0,DEMO-1,BKAF,HOLD,LIMIT,GTC,10,100.00         | no es válido en side",
            "0,DEMO-1,BKAF,BUY,STOP,GTC,10,100.00           | no es válido en type",
            "0,DEMO-1,BKAF,BUY,LIMIT,DAY,10,100.00          | no es válido en tif",
            "0,DEMO-1,BKAF,BUY,LIMIT,GTC,0,100.00           | la cantidad debe ser mayor que cero",
            "0,DEMO-1,BKAF,BUY,LIMIT,GTC,10,                | una orden LIMIT necesita precio",
            "0,DEMO-1,BKAF,BUY,MARKET,,10,100.00            | una orden MARKET no lleva precio",
            "0,DEMO-1,BKAF,BUY,MARKET,GTC,10,               | una orden MARKET no puede ser GTC",
            "0,DEMO-1,BKAF,BUY,LIMIT,GTC,10,100.001         | tick",
            "0,DEMO-1,bkaf1,BUY,LIMIT,GTC,10,100.00         | Ticker no válido",
            "0,DEMO-1,BKAF,BUY,IOC,GTC,10,100.00            | ya fija el TIF",
    })
    void errorsCarryLineNumber(String row, String message) {
        assertThatThrownBy(() -> parse("offset_ms,account,ticker,side,type,tif,quantity,price\n" + row.trim()))
                .isInstanceOf(CsvFormatException.class)
                .hasMessageStartingWith("Línea 2: ")
                .hasMessageContaining(message.trim())
                .satisfies(e -> assertThat(((CsvFormatException) e).line()).isEqualTo(2));
    }

    @Test
    @DisplayName("un CSV vacío o solo con cabecera no tiene órdenes")
    void empty() {
        assertThat(parse("")).isEmpty();
        assertThat(parse("offset_ms,account,ticker,side,type,tif,quantity,price\n")).isEmpty();
    }

    @Test
    @DisplayName("la sesión de ejemplo incluida tiene 40 órdenes válidas de BKAF/NOVA/ORBX y DEMO-1..3")
    void bundledSession() throws Exception {
        List<HistoricalOrder> orders;
        try (Reader reader = BookafCommands.Replay.open("classpath:replay/sesion-ejemplo.csv")) {
            orders = parser.parse(reader);
        }
        assertThat(orders).hasSize(40);
        assertThat(orders.stream().map(o -> o.ticker().symbol()).collect(Collectors.toSet()))
                .isEqualTo(Set.of("BKAF", "NOVA", "ORBX"));
        assertThat(orders.stream().map(o -> o.accountId().value()).collect(Collectors.toSet()))
                .isEqualTo(Set.of("DEMO-1", "DEMO-2", "DEMO-3"));
        assertThat(orders).extracting(HistoricalOrder::offsetMillis).isSorted();
    }
}
