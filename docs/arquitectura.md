# BookAF · Contratos de arquitectura

Documento normativo del orquestador. El developer implementa **exactamente** esto; cualquier desviación se propone antes al orquestador.
Paquete raíz: `dev.pedrogomez.bookaf`. Java 21. Spring Boot 4.2.0 (Jackson 3, `tools.jackson.*`).

## 1. Módulos y dependencias

```
bookaf-domain                         (0 deps de producción)
bookaf-application  ──► domain
bookaf-adapters/
  bookaf-adapter-in-rest     ──► application   (spring-webmvc, SSE)
  bookaf-adapter-in-ws       ──► application   (spring-websocket, JSON crudo)
  bookaf-adapter-in-cli      ──► application   (picocli)
  bookaf-adapter-out-persistence-memory ──► application
  bookaf-adapter-out-persistence-jpa    ──► application   (JPA, Flyway, PostgreSQL)
  bookaf-adapter-out-market-sim         ──► application
  bookaf-adapter-out-outbox             ──► application   (spring-jdbc, sin depender de jpa)
bookaf-bootstrap     ──► todo lo anterior (wiring, trazado de puertos, estáticos)
bookaf-architecture-tests ──► todo (scope test, ArchUnit)
```

Reglas: ningún adaptador depende de otro; `domain` y `application` no llevan anotaciones de framework; el wiring de los servicios de aplicación se hace con `@Configuration` en `bootstrap`.

## 2. Dominio (`..domain`)

### 2.1 `shared` — Value Objects (records inmutables, validan en el constructor compacto)
| Tipo | Representación | Reglas |
|---|---|---|
| `Money` | `BigDecimal amount`, escala 2, `HALF_EVEN` | puede ser negativo (saldos); `plus`, `minus`, `times(BigDecimal)`, `negate`, `isNegative`, `compareTo`; `Money.of("12.34")`, `Money.ZERO`. Moneda única EUR (ADR). |
| `Price` | `BigDecimal value`, escala 2 (tick 0,01) | `> 0`; rechaza escala > 2 sin redondear (`IllegalArgumentException`); `times(Quantity) → Money`; `deviationFrom(Price ref) → BigDecimal` (fracción absoluta, escala 6). |
| `Quantity` | `long units` | `> 0` para órdenes; `Quantity.ZERO` permitido solo vía `zero()` para acumuladores; `plus`, `minus` (nunca negativo), `min`. |
| `Ticker` | `String symbol` | `^[A-Z]{1,6}$` |
| `OrderId` | `String value` | no vacío; `OrderId.next(long seq)` → `"O-" + seq` |
| `AccountId` | `String value` | `^[A-Z0-9-]{1,32}$` |
| `TradeId`, `EntryId` | `String value` | `"T-"+seq`, `"J-"+seq` |

Excepción base del dominio: `DomainException extends RuntimeException` con `String code()`.

### 2.2 `order`
- `Side { BUY, SELL }`, `OrderType { LIMIT, MARKET }`, `TimeInForce { GTC, IOC, FOK }`.
  Los «4 tipos» de la UI: `LIMIT`=LIMIT+GTC, `MARKET`=MARKET (+IOC implícito), `IOC`=LIMIT+IOC, `FOK`=LIMIT+FOK (MARKET+FOK también válido).
- `OrderStatus { NEW, PARTIALLY_FILLED, FILLED, CANCELLED, REJECTED }`.
- `CancelReason { USER, IOC_REMAINDER, FOK_INSUFFICIENT_LIQUIDITY, MARKET_NO_LIQUIDITY, MARKET_PROTECTION, PRICE_BAND, DEMO_RESET, SELF_TRADE_PREVENTION }`.
- `Order` (entidad mutable, encapsulada): `id, accountId, ticker, side, type, tif, limitPrice (Optional<Price>, vacío si MARKET), original, filled, status, cancelReason, sequence (long, prioridad temporal), acceptedAt (Instant)`.
  `remaining() = original − filled` (invariante `filled + remaining == original` siempre). `fill(Quantity)`, `cancel(CancelReason)`, `isActive()`. Fábricas `Order.limit(...)`, `Order.market(...)` (sobrecarga con `Optional<Price> protectionPrice`). Validación: LIMIT exige precio, MARKET lo prohíbe; MARKET+GTC prohibido; solo una MARKET lleva precio de protección.
  **Precio de protección** (`Optional<Price> protectionPrice()`, solo MARKET): una BUY no casa por encima y una SELL no casa por debajo. Lo fija `OrderService` al aceptar la orden con la misma referencia que el riesgo: BUY `ref·(1+collar)` redondeado hacia abajo al tick y SELL `ref·(1−collar)` redondeado hacia arriba. Sin referencia no se fija (el riesgo la rechaza con `NO_REFERENCE_PRICE`). Una MARKET sin protección casa a cualquier precio (solo en tests de dominio). `acceptsPrice(Price)` aplica el límite o la protección.

### 2.3 `book` — `OrderBook` (agregado por ticker)
- Bids `TreeMap<Price, ArrayDeque<Order>>` descendente, asks ascendente. FIFO por nivel = prioridad precio-tiempo.
- Contiene su `VolatilityCircuitBreaker` y `Optional<Price> lastPrice`.
- `MatchResult submit(Order incoming, Instant now)`:
  1. Si el breaker está `HALTED` en `now` → `MarketHaltedException` (code `MARKET_HALTED`), sin efectos.
  2. **FOK**: si la liquidez cruzable (respetando límite y banda de precio) `< remaining` → orden `CANCELLED(FOK_INSUFFICIENT_LIQUIDITY)`, 0 trades.
  3. Casa contra el lado contrario mientras haya cruce: precio de ejecución = precio del *maker* (resting). Cada match produce `Trade(id, ticker, price, qty, buyOrderId, sellOrderId, buyAccount, sellAccount, aggressor Side, executedAt, sequence)`.
  4. **Banda LULD**: antes de cada match, si el precio del maker queda fuera de `breaker.band(now)` → se detiene el casado, `breaker.trip(now)`, el resto de la agresora se cancela con `PRICE_BAND` (aunque sea GTC: así nunca queda cruzado) y `MatchResult.haltTriggered = true`.
  5. Resto: GTC LIMIT descansa en el libro; IOC → `CANCELLED(IOC_REMAINDER)`; MARKET → `CANCELLED(MARKET_PROTECTION)` si lo que la detuvo fue su precio de protección, o `CANCELLED(MARKET_NO_LIQUIDITY)` si se acabó el libro.
  **Prevención de auto-cruce (STP)**: si la agresora iba a casar con una orden en reposo de su misma cuenta (tras comprobar el límite o la protección y la banda), esa orden se cancela con `SELF_TRADE_PREVENTION` y el casado sigue con el siguiente maker. En una FOK la liquidez propia no cuenta como cruzable (y la FOK que falla no cancela nada). La FOK de MARKET cuenta solo la liquidez dentro de su protección.
  6. Tras cada trade: `breaker.recordTrade(price, now)`, `lastPrice = price`.
- `MatchResult(Order incoming, List<Trade> trades, List<Order> touchedMakers, boolean haltTriggered, List<Order> selfTradeCancelled)` (se mantiene el constructor de 4 argumentos, con `selfTradeCancelled` vacío). El servicio libera las reservas de `selfTradeCancelled` y publica su `order.cancelled`.
- `Order cancel(OrderId, Instant)` → `OrderNotFoundException` si no está en el libro.
- `BookSnapshot snapshot(int depth, Instant now)` → `BookSnapshot(ticker, List<Level> bids, List<Level> asks, Optional<Price> lastPrice, Optional<Money> spread, MarketStatus status, Optional<Instant> haltedUntil)`; `Level(Price price, Quantity total, int orders)`.
- `Optional<Price> bestBid()`, `bestAsk()`; `List<Order> openOrders()`; `Optional<Order> find(OrderId)`; `void restore(Order)` (para reconstruir desde persistencia, sin casar).
- **Invariante**: tras cualquier `submit`, `bestBid < bestAsk` (o algún lado vacío).

### 2.4 `breaker` — `VolatilityCircuitBreaker`
- Config `BreakerConfig(BigDecimal threshold = 0.10, Duration window = 30s, Duration cooldown = 15s)`.
- Estado: `MarketStatus { OPEN, HALTED }`, ventana de `(Instant, Price)`, `haltedUntil`.
- `PriceBand band(Instant now)`: referencia = precio más antiguo dentro de la ventana (o `lastPrice` si la ventana está vacía); banda `[ref·(1−t), ref·(1+t)]` redondeada hacia dentro al tick. Sin referencia → banda abierta.
- `recordTrade(Price, Instant)`, `trip(Instant)`, `MarketStatus status(Instant now)` (reanuda sola al vencer el cooldown: limpia la ventana y toma como referencia el último precio), `Optional<Instant> haltedUntil()`.
- `List<BreakerTransition> drainTransitions()` para que la aplicación emita `MarketHalted` / `MarketResumed`.

### 2.5 `account` — `Account` (proyección de saldos, se modifica solo aplicando asientos)
- `id, displayName, RiskProfile risk, Money cash, Map<Ticker, Long> positions, Map<OrderId, Reservation> reservations`.
- `Reservation(OrderId orderId, Money cash, Ticker ticker, long shares, Money exposure)` — BUY reserva `cash` (notional + fee máx.), SELL reserva `shares`; ambas reservan `exposure` = notional pendiente.
- `availableCash() = cash − Σ reservas cash`; `availableShares(Ticker)`; `openExposure() = Σ exposure`.
- `reserve(Reservation)`, `release(OrderId)`, `adjustReservationAfterFill(...)` (o `release` + `reserve` del resto — a elección del developer, documentado).
- `apply(Posting)` — única vía de cambiar `cash`/`positions`; ignora postings de otras cuentas.
- `RiskProfile(Money maxExposure, Optional<BigDecimal> fatFingerThreshold /*0.05*/, boolean marketMaker)`.

### 2.6 `risk` — `PreTradeRiskPolicy` (pura, sin estado)
`RiskDecision evaluate(Order candidate, Account account, Optional<Price> referencePrice, BigDecimal feeRate, BigDecimal marketCollar /*0.10*/)`
- `RiskDecision` sealed: `Approved(Reservation reservation)` | `Rejected(RiskRejection reason, String detail)`.
- `RiskRejection { INSUFFICIENT_BUYING_POWER, INSUFFICIENT_SHARES, EXPOSURE_LIMIT, FAT_FINGER, NO_REFERENCE_PRICE }`.
- Orden de comprobación: referencia (MARKET sin precio de referencia → `NO_REFERENCE_PRICE`) → fat-finger (solo LIMIT con referencia; desviación `>` umbral) → exposición (`openExposure + notional > maxExposure`) → poder de compra (BUY: `notional + fee máx ≤ availableCash`) / tenencia (SELL: `qty ≤ availableShares`).
- Notional: LIMIT = `limit × qty`; MARKET con protección = `protectionPrice × qty`; MARKET sin protección = `ref × (1 + collar) × qty` (CEILING). Comisión máxima reservada: `CEILING(notional × feeRate)`. `PreTradeRiskPolicy.protectionPrice(Side, Price ref, BigDecimal collar)`.

### 2.7 `ledger` — `DoubleEntryLedger`
- `LedgerAccount(AccountId owner, LedgerAccountKind kind, String asset)`; `kind { CASH, SECURITIES, FEES, EQUITY }`; `asset` = `"EUR"` o el ticker.
- `Posting(LedgerAccount account, Direction direction, BigDecimal amount /*>0*/, String asset)`; `Direction { DEBIT, CREDIT }`. Convención: DEBIT = aumento del saldo de la cuenta del titular; CREDIT = disminución.
- `JournalEntry(EntryId id, long sequence, Instant postedAt, EntryKind kind /*DEPOSIT, TRADE, FEE...*/, String description, Optional<TradeId> tradeId, List<Posting> postings, String previousHash, String hash)`.
  Constructor: **por cada asset, ΣDEBIT = ΣCREDIT** o `UnbalancedEntryException`; mínimo 2 postings; inmutable (listas copiadas).
  `hash = SHA-256(previousHash | sequence | postedAt | kind | postings canónicos)` en hex (usar `java.security.MessageDigest`, es JDK).
- `DoubleEntryLedger`: `JournalEntry post(EntryDraft draft)` (asigna sequence, encadena hash), `List<JournalEntry> recent(int)`, `IntegrityReport verify()`, `BigDecimal balanceOf(LedgerAccount)`.
  `IntegrityReport(boolean balanced, boolean chainIntact, Map<String, BigDecimal> totalDebits, Map<String, BigDecimal> totalCredits, long entries, Optional<Long> firstBrokenSequence)`.
- `TradeSettlement.entryFor(Trade, BigDecimal feeRate, AccountId house)` → `EntryDraft(kind, description, tradeId, postings)`. La regla que manda es **Σ DEBIT = Σ CREDIT por asset**. Forma canónica:
  - CREDIT comprador CASH `p·q + fee`
  - DEBIT vendedor CASH `p·q − fee`
  - DEBIT HOUSE FEES `2·fee`
  - DEBIT comprador SECURITIES[ticker] `q` · CREDIT vendedor SECURITIES[ticker] `q`
  Comprobación: DEBIT EUR = `p·q − fee + 2·fee = p·q + fee` = CREDIT EUR ✓.
  `fee = floor(p·q·feeRate, 2)` por trade (FLOOR, a favor del cliente: así nunca supera la comisión máxima CEILING reservada, ADR 0002), `feeRate` por defecto `0.0005` (5 pb).
- Depósitos semilla: DEBIT cuenta CASH / CREDIT `SYSTEM:EQUITY:EUR`; títulos: DEBIT cuenta SECURITIES[T] / CREDIT `SYSTEM:EQUITY:T`.

### 2.8 `event` — `DomainEvent` (sealed interface, records)
`OrderAccepted`, `OrderRejected(reason)`, `OrderCancelled(reason)`, `TradeExecuted`, `MarketHalted(ticker, until, referencePrice, triggerPrice)`, `MarketResumed`, `LedgerEntryPosted(entryId, sequence)`. Todos con `Instant occurredAt`.

## 3. Aplicación (`..application`)

### 3.1 `port.in` (interfaces + records de comando/resultado en el mismo paquete)
| Puerto | Métodos |
|---|---|
| `SubmitOrderUseCase` | `SubmitOrderResult submit(SubmitOrderCommand)` — comando: `Optional<String> idempotencyKey, AccountId, Ticker, Side, OrderType, TimeInForce, Quantity, Optional<Price>`. Resultado: `OrderView order, List<TradeView> trades, boolean replayed, boolean haltTriggered`. Riesgo rechazado → `OrderRejectedException(RiskRejection, detail, OrderView)`. Misma clave con payload distinto → `IdempotencyConflictException`. |
| `CancelOrderUseCase` | `OrderView cancel(AccountId, OrderId)` (`OrderNotFoundException`, `NotOrderOwnerException`) |
| `GetOrderBookUseCase` | `BookSnapshot snapshot(Ticker, int depth)`, `List<Ticker> tickers()`, `Optional<OrderView> order(OrderId)`, `List<TradeView> recentTrades(Ticker, int)` |
| `GetLedgerAuditUseCase` | `List<JournalEntry> recentEntries(int)`, `IntegrityReport integrity()`, `List<AccountView> accounts()` |
| `ReplayMarketUseCase` | `ReplaySummary replay(List<HistoricalOrder>)` — `HistoricalOrder(offsetMillis, AccountId, Ticker, Side, OrderType, TimeInForce, Quantity, Optional<Price>)`; resumen: enviadas, aceptadas, rechazadas, trades, halts. El parseo CSV vive en el adaptador CLI. |
| `ManageChaosUseCase` | `ChaosOutcome flashCrash(Ticker, BigDecimal percent)`, `ChaosOutcome burst(Ticker, int count)`, `void setMarketMakers(boolean)`, `boolean marketMakersEnabled()`, `void resetDemo()` |
| `StreamEventsUseCase` | `Subscription subscribe(Consumer<EventEnvelope>)` |
| `RelayEventsUseCase` | `void relay(EventEnvelope)` — entrada de eventos ya confirmados (outbox o publisher en memoria) |

`EventEnvelope(String id, String type, Instant occurredAt, Map<String,Object> payload)` — `payload` solo con `String`, `Number`, `Boolean`, `List`, `Map` (lo serializa el adaptador). Tipos: `order.accepted`, `order.rejected`, `order.cancelled`, `trade.executed`, `market.halted`, `market.resumed`, `ledger.posted`, `book.changed`, `port.touched`, `trace.completed`, `chaos.applied`, `demo.reset`.

### 3.2 `port.out`
| Puerto | Métodos |
|---|---|
| `OrderBookRepository` | `OrderBook load(Ticker)`, `void save(OrderBook)`, `List<Ticker> tickers()`, `void resetAll(Map<Ticker, Price> openingPrices)` |
| `LedgerRepository` | `JournalEntry append(EntryDraft)`, `List<JournalEntry> recent(int)`, `IntegrityReport verify()`, `void reset()` |
| `AccountRepository` | `Optional<Account> find(AccountId)`, `void save(Account)`, `List<Account> all()`, `void reset()` |
| `IdempotencyStore` | `Optional<StoredResult> find(String key)`, `void save(String key, String fingerprint, SubmitOrderResult)`, `void reset()` — `StoredResult(fingerprint, result)` |
| `MarketDataFeed` | `void setLiquidityEnabled(boolean)`, `boolean liquidityEnabled()`, `void reseed()` (el simulador de market makers lo implementa) |
| `EventPublisher` | `void publish(EventEnvelope)` — dentro de la transacción; la implementación garantiza entrega **tras commit** |
| `TransactionRunner` | `<T> T inTransaction(Supplier<T>)` — todo o nada |
| `ClockPort` | `Instant now()` |
| `TradeRepository` | `void saveAll(List<Trade>)`, `List<Trade> recent(Ticker, int)`, `void reset()` |
| `SequencePort` | `long next(String sequenceName)` (ids de órdenes, trades, asientos) |

### 3.3 Servicios
- `OrderService implements SubmitOrderUseCase, CancelOrderUseCase` — flujo `submit`: **sequencer global** (`ReentrantLock` justo, un único escritor: ADR) → `TransactionRunner` → idempotencia (fingerprint = SHA-256 de los campos canónicos) → cargar cuenta → `PreTradeRiskPolicy` → reservar → `book.submit` → por cada trade: asiento `TradeSettlement` vía `LedgerRepository.append`, `Account.apply` en comprador, vendedor y casa, ajustar reservas de taker y makers → liberar reservas de órdenes terminadas → guardar libro, cuentas, trades, idempotencia → publicar eventos (`order.*`, `trade.executed`, `ledger.posted`, `book.changed`, `market.*`).
- `QueryService implements GetOrderBookUseCase, GetLedgerAuditUseCase`.
- `ChaosService implements ManageChaosUseCase` — `flashCrash`: la cuenta `CHAOS-1` (sin fat-finger) envía SELL LIMIT IOC a `last·(1−percent)` por toda la profundidad de bids → la banda LULD detiene el barrido al −10 % y salta el halt. `burst`: N órdenes aleatorias deterministas (semilla) alrededor del mid desde cuentas `DEMO-*`. `resetDemo`: resetea repos, re-siembra cuentas (§4) y llama `MarketDataFeed.reseed()`.
- `ReplayService implements ReplayMarketUseCase`.
- `EventHub implements StreamEventsUseCase, RelayEventsUseCase` — fan-out a suscriptores (`CopyOnWriteArrayList`), un suscriptor que lanza se desuscribe.
- `DemoSeed` — datos semilla (§4), plain Java.

## 4. Semilla de demo
- Tickers ficticios y precio de apertura: `BKAF 100.00`, `NOVA 42.50`, `ORBX 250.00`.
- Cuentas: `DEMO-1` «Tu cuenta» (100 000,00 EUR; 500 de cada ticker; exposición máx. 250 000; fat-finger 5 %), `DEMO-2`, `DEMO-3` (igual, para ráfagas), `MM-1`, `MM-2` (10 000 000 EUR; 100 000 de cada; market maker; sin fat-finger; exposición 50 000 000), `CHAOS-1` (50 000 000 EUR; 1 000 000 de cada; sin fat-finger), `HOUSE` (comisiones), `SYSTEM` (equity de siembra).
- Todo saldo inicial entra por asientos de depósito (el ledger cuadra desde el asiento 1).

## 5. Adaptadores (resumen de contrato)
- **REST** `/api`: `POST /orders` (cabecera `Idempotency-Key` opcional; 201 nueva, 200 + `Idempotent-Replayed: true` si repetida), `GET /orders/{id}`, `DELETE /orders/{id}?accountId=`, `GET /tickers`, `GET /book/{ticker}?depth=10`, `GET /trades?ticker=&limit=`, `GET /accounts`, `GET /ledger/entries?limit=50`, `GET /ledger/integrity`, `POST /chaos/flash-crash {ticker, percent}`, `POST /chaos/burst {ticker, count}`, `POST /chaos/market-makers {enabled}`, `GET /chaos/market-makers`, `POST /demo/reset`, `GET /events/stream` (SSE), `GET /system/info` (perfil, adaptador de persistencia, versión).
  Importes y precios **siempre como string decimal** (`"100.25"`). Errores RFC 9457 `application/problem+json` con `type` `urn:bookaf:problem:<code-kebab>`, `title`, `status`, `detail`, `instance`, y extensiones `code`, `requestId`. Mapeo: validación 400, riesgo 422, idempotencia conflictiva 422, halt 409, no encontrado 404, no propietario 403. `X-Request-Id` se acepta o se genera y se devuelve siempre.
- **WS** `/ws/market`: JSON. Cliente → `{"type":"subscribe","ticker":"BKAF"}`, `{"type":"submit", ...mismos campos que REST}`. Servidor → `{"type":"book","snapshot":...}` en cada `book.changed` del ticker suscrito, `{"type":"ack"|"error", ...}`.
- **CLI** (`--spring.profiles.active=cli[,postgres]`, `--spring.main.web-application-type=none`): `submit`, `cancel`, `book`, `audit`, `replay <csv>`. CSV: `offset_ms,account,ticker,side,type,tif,quantity,price`.
- **Memoria** (perfil `memory`, por defecto): todo-o-nada por transacción (staging de escrituras y aplicación en commit); eventos entregados a `RelayEventsUseCase` tras commit.
- **JPA** (perfil `postgres`): Flyway `V1__esquema.sql` con `orders`, `trades`, `accounts`, `account_positions`, `reservations`, `ledger_entries` + `ledger_postings` (trigger que **prohíbe UPDATE y DELETE**; `TRUNCATE` permitido solo para el reset de demo), `idempotency_keys`, `outbox`, `sequences`. Entidades JPA ≠ entidades de dominio (mappers). `EventPublisher` JPA escribe en `outbox` en la misma transacción. Caché write-through de libros; al arrancar reconstruye libros desde órdenes abiertas (`OrderBook.restore`). El estado del breaker no se persiste (ADR).
- **Outbox** (perfil `postgres`): relay con `JdbcClient`, `SELECT … FOR UPDATE SKIP LOCKED LIMIT 100` cada 100 ms, `RelayEventsUseCase.relay`, marca `published_at`.
- **Market sim**: implementa `MarketDataFeed`; cada ~400 ms MM-1/MM-2 recotizan 5 niveles por lado alrededor de un precio justo con paseo aleatorio suave (cancelan sus órdenes anteriores y envían nuevas vía `SubmitOrderUseCase`/`CancelOrderUseCase`); durante `HALTED` no cotizan; `reseed()` coloca el libro inicial determinista.

## 6. Bootstrap — trazado de puertos
- Todos los beans de puertos `in` y `out` se envuelven con un proxy JDK (`PortTracer`) que mide `System.nanoTime()` y emite `port.touched` vía `RelayEventsUseCase` (no por outbox: es telemetría efímera):
  `{traceId, step, layer: DRIVING_ADAPTER|PORT_IN|PORT_OUT, port, method, adapter (clase simple del impl), startedAtMs (offset desde el inicio de la traza), durationMs (3 decimales), outcome: OK|ERROR}`.
- `TraceContext` (ThreadLocal) con `traceId` = `X-Request-Id` (filtro servlet en bootstrap), el id de mensaje WS o uno generado. La primera llamada a un `port.in` sin traza activa abre una.
- Al cerrar el `port.in` raíz: `trace.completed {traceId, totalMs, outPortsMs, domainMs = total − outPorts, steps}`.
- Las trazas del market sim se emiten muestreadas (1 de cada 20) para no saturar el SSE; las de usuario, siempre.
