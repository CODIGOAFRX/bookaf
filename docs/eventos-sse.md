# Contrato de eventos SSE · `GET /api/events/stream`

Cada evento lleva `id` igual al id del sobre y `event` igual al tipo. `data` es `{"id","type","occurredAt" (ISO-8601),"payload"}`.
Precios e importes van como **string decimal** y cantidades como **número entero**. Los campos opcionales **se omiten** cuando no hay valor.
Al conectar llega el comentario «conectado» con `retry: 3000`, y después un comentario «latido» cada 15 s.

| Tipo | Campos del payload |
|---|---|
| `order.accepted` | `orderId, accountId, ticker, side, type, tif, quantity`, más `limitPrice` opcional |
| `order.rejected` | `orderId, accountId, ticker, reason` (`INSUFFICIENT_BUYING_POWER`, `INSUFFICIENT_SHARES`, `EXPOSURE_LIMIT`, `FAT_FINGER`, `NO_REFERENCE_PRICE`), `detail` |
| `order.cancelled` | `orderId, accountId, ticker, reason, filled, cancelled`. Valores de `reason`: `USER, IOC_REMAINDER, FOK_INSUFFICIENT_LIQUIDITY, MARKET_NO_LIQUIDITY, MARKET_PROTECTION, PRICE_BAND, DEMO_RESET, SELF_TRADE_PREVENTION` |
| `trade.executed` | `tradeId, ticker, price, quantity, notional, buyOrderId, sellOrderId, buyAccount, sellAccount, aggressor, executedAt, sequence` |
| `market.halted` | `ticker, until`, más `referencePrice` y `triggerPrice` opcionales |
| `market.resumed` | `ticker`, más `referencePrice` opcional |
| `ledger.posted` | `entryId, sequence` |
| `book.changed` | `ticker, bids[], asks[]` (cada nivel es `{price, quantity, orders}`) y `status` (`OPEN` o `HALTED`), más `lastPrice`, `spread` y `haltedUntil` opcionales. La profundidad es 10 |
| `chaos.applied` | `action` (`flash-crash` o `burst`), `ticker, ordersSubmitted, ordersRejected, trades, haltTriggered, detail`, más `lastPrice`, `targetPrice` y `haltedUntil` opcionales |
| `demo.reset` | `accounts, entries` |
| `port.touched` | `traceId, origin` (`REST`, `WS`, `CLI` o `SIM`), `step, layer` (`DRIVING_ADAPTER`, `PORT_IN` o `PORT_OUT`), `port, method, adapter, startedAtMs, durationMs` (números con 3 decimales), `outcome` (`OK` o `ERROR`) |
| `trace.completed` | `traceId, origin, rootPort, rootMethod, totalMs, outPortsMs, domainMs, adapterMs, steps` |

## Detalles de la traza
- El `step` 1 es siempre `DRIVING_ADAPTER`, con `port` REST, WebSocket o CLI. En REST, `method` es del tipo «POST /api/orders» y `adapter` es el controlador.
- En `PORT_IN`, `adapter` es el servicio (`OrderService`). En `PORT_OUT`, `adapter` es la clase real (`InMemoryLedgerRepository` o `JpaLedgerRepository`).
- **Los pasos se emiten al terminar cada llamada**, así que llegan desordenados: primero los out, luego el in y al final el adaptador. Agrúpalos por `traceId` y ordénalos por `step`. `trace.completed` llega siempre el último.
- `TransactionRunner` aparece como paso pero no suma en `outPortsMs`. `domainMs = totalMs − outPortsMs`, y `adapterMs` es la petición entera.
- Las trazas `SIM` (simulador y housekeeping) llegan muestreadas, 1 de cada 20.

## API REST útil para la UI (ver `bookaf-adapter-in-rest`)
- `GET /api/tickers` devuelve `["BKAF","NOVA","ORBX"]`. `GET /api/book/{t}?depth=10`. `GET /api/trades?ticker=&limit=`. `GET /api/accounts`. `GET /api/ledger/entries?limit=50`. `GET /api/ledger/integrity`. `GET /api/system/info`.
- `POST /api/orders`: cuerpo `{accountId, ticker, side, type: LIMIT|MARKET|IOC|FOK, tif?, quantity, price?}`, con la cabecera `Idempotency-Key` opcional. Devuelve 201 si la orden es nueva, y 200 con `Idempotent-Replayed: true` si es una repetición.
- Los errores son `application/problem+json`, con `type` `urn:bookaf:problem:*` y las extensiones `code` y `requestId`. Códigos: 400, 403, 404, 409 (`MARKET_HALTED`) y 422 (riesgo o idempotencia).
- Caos: `POST /api/chaos/flash-crash {ticker, percent}` (fracción, por ejemplo `0.12`), `POST /api/chaos/burst {ticker, count}`, `POST/GET /api/chaos/market-makers {enabled}` y `POST /api/demo/reset` (204).
- WebSocket `/ws/market`: `{"type":"subscribe","ticker":"BKAF"}` devuelve `{"type":"book","snapshot":…}`. `{"type":"submit","order":{…}}` devuelve `ack` o `error`.
