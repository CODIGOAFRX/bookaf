package dev.pedrogomez.bookaf.adapter.in.cli;

import dev.pedrogomez.bookaf.application.port.in.HistoricalOrder;
import dev.pedrogomez.bookaf.domain.order.OrderType;
import dev.pedrogomez.bookaf.domain.order.Side;
import dev.pedrogomez.bookaf.domain.order.TimeInForce;
import dev.pedrogomez.bookaf.domain.shared.AccountId;
import dev.pedrogomez.bookaf.domain.shared.Price;
import dev.pedrogomez.bookaf.domain.shared.Quantity;
import dev.pedrogomez.bookaf.domain.shared.Ticker;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Lee un histórico de órdenes en CSV: {@code offset_ms,account,ticker,side,type,tif,quantity,price}.
 * <ul>
 *   <li>La cabecera es opcional (se reconoce si la primera línea útil empieza por {@code offset_ms}).</li>
 *   <li>Se ignoran las líneas vacías y las que empiezan por {@code #}.</li>
 *   <li>{@code type}: LIMIT o MARKET, o los atajos IOC y FOK (= LIMIT con ese TIF).</li>
 *   <li>{@code tif} vacío: GTC para LIMIT e IOC para MARKET. {@code price} vacío solo en MARKET.</li>
 * </ul>
 * Cualquier fallo lanza {@link CsvFormatException} con el número de línea.
 */
public final class HistoricalOrderCsvParser {

    static final List<String> HEADER = List.of("offset_ms", "account", "ticker", "side", "type", "tif", "quantity",
            "price");

    /** Error de formato en una línea concreta del CSV. */
    public static final class CsvFormatException extends IllegalArgumentException {

        private final int line;

        CsvFormatException(int line, String message, Throwable cause) {
            super("Línea " + line + ": " + message, cause);
            this.line = line;
        }

        public int line() {
            return line;
        }
    }

    public List<HistoricalOrder> parse(Reader source) {
        List<HistoricalOrder> orders = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(source)) {
            String raw;
            int lineNumber = 0;
            boolean firstUseful = true;
            while ((raw = reader.readLine()) != null) {
                lineNumber++;
                String line = lineNumber == 1 && raw.startsWith("﻿") ? raw.substring(1) : raw;
                if (line.isBlank() || line.stripLeading().startsWith("#")) {
                    continue;
                }
                if (firstUseful) {
                    firstUseful = false;
                    if (line.trim().toLowerCase(Locale.ROOT).startsWith("offset_ms")) {
                        continue;
                    }
                }
                orders.add(parseLine(line, lineNumber));
            }
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo leer el CSV", e);
        }
        return orders;
    }

    private static HistoricalOrder parseLine(String line, int number) {
        String[] cells = line.split(",", -1);
        if (cells.length != HEADER.size()) {
            throw new CsvFormatException(number, "se esperaban " + HEADER.size() + " columnas ("
                    + String.join(",", HEADER) + ") y hay " + cells.length, null);
        }
        for (int i = 0; i < cells.length; i++) {
            cells[i] = cells[i].trim();
        }
        try {
            long offset = parseLong(cells[0], "offset_ms");
            if (offset < 0) {
                throw new IllegalArgumentException("offset_ms no puede ser negativo");
            }
            AccountId account = AccountId.of(cells[1].toUpperCase(Locale.ROOT));
            Ticker ticker = Ticker.of(cells[2].toUpperCase(Locale.ROOT));
            Side side = parseEnum(Side.class, cells[3], "side", "BUY o SELL");
            String rawType = cells[4].toUpperCase(Locale.ROOT);
            OrderType type;
            TimeInForce tif;
            if (rawType.equals("IOC") || rawType.equals("FOK")) {
                type = OrderType.LIMIT;
                tif = TimeInForce.valueOf(rawType);
                if (!cells[5].isEmpty() && !cells[5].equalsIgnoreCase(rawType)) {
                    throw new IllegalArgumentException("el tipo " + rawType + " ya fija el TIF");
                }
            } else {
                type = parseEnum(OrderType.class, rawType, "type", "LIMIT, MARKET, IOC o FOK");
                tif = cells[5].isEmpty() ? (type == OrderType.MARKET ? TimeInForce.IOC : TimeInForce.GTC)
                        : parseEnum(TimeInForce.class, cells[5], "tif", "GTC, IOC o FOK");
            }
            long quantity = parseLong(cells[6], "quantity");
            if (quantity <= 0) {
                throw new IllegalArgumentException("la cantidad debe ser mayor que cero");
            }
            Optional<Price> price = cells[7].isEmpty() ? Optional.empty() : Optional.of(Price.of(cells[7]));
            if (type == OrderType.LIMIT && price.isEmpty()) {
                throw new IllegalArgumentException("una orden LIMIT necesita precio");
            }
            if (type == OrderType.MARKET && price.isPresent()) {
                throw new IllegalArgumentException("una orden MARKET no lleva precio");
            }
            if (type == OrderType.MARKET && tif == TimeInForce.GTC) {
                throw new IllegalArgumentException("una orden MARKET no puede ser GTC");
            }
            return new HistoricalOrder(offset, account, ticker, side, type, tif, Quantity.of(quantity), price);
        } catch (CsvFormatException e) {
            throw e;
        } catch (IllegalArgumentException e) {
            throw new CsvFormatException(number, e.getMessage(), e);
        }
    }

    private static long parseLong(String raw, String column) {
        try {
            return Long.parseLong(raw);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("«" + raw + "» no es un entero válido en " + column);
        }
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> type, String raw, String column, String allowed) {
        try {
            return Enum.valueOf(type, raw.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("«" + raw + "» no es válido en " + column + " (" + allowed + ")");
        }
    }
}
