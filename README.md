# BookAF

**Motor de órdenes bursátiles con riesgo pre-trade y contabilidad de doble partida.**
Java 21, Spring Boot 4 y Maven multimódulo, con **arquitectura hexagonal estricta** y un frontend en HTML, CSS y JavaScript sin frameworks que enseña la arquitectura funcionando en vivo.

**Demo en vivo:** [pedrogomez.dev/proyecto/bookaf](https://pedrogomez.dev/proyecto/bookaf/) (Cloudflare Containers con el perfil memory; la primera visita tarda unos segundos en arrancar la JVM).

> Todos los datos son simulados. Los tickers (BKAF, NOVA, ORBX) son ficticios y no representan a ninguna empresa real.

![BookAF en escritorio: ficha de orden, precio grande y libro de BKAF, la cinta con un tramo por puerto cuya longitud es su latencia y el hexágono con la traza de una orden MARKET](docs/img/escritorio.png)

<p align="center"><img src="docs/img/movil.png" alt="BookAF en móvil: barra superior, presets y ficha de orden" width="300"></p>

## Qué hace

| Pieza | Qué hace |
|---|---|
| **Order book** | Prioridad precio-tiempo, con órdenes `LIMIT`, `MARKET` (con precio de protección), `IOC` y `FOK`, y prevención de auto-cruce |
| **Riesgo pre-trade** | Comprueba poder de compra y tenencia, límite de exposición por cuenta y bloqueo *fat-finger* por desviación respecto al último precio |
| **Circuit breaker LULD** | Banda de ±10 % sobre una ventana deslizante, aplicada *durante* el casado: ninguna ejecución sale de la banda, el valor pasa a `HALTED` 15 s y después reanuda solo |
| **Ledger de doble partida** | Multi-activo (EUR y títulos): cada asiento cuadra por activo, solo admite añadir, va encadenado con SHA-256 y tiene un trigger que impide `UPDATE` y `DELETE` en PostgreSQL |
| **API** | REST con importes como strings decimales, `Idempotency-Key`, errores RFC 9457 `ProblemDetail`, `X-Request-Id` y SSE, más WebSocket y una CLI con picocli |
| **Trazado de puertos** | Proxies en `bootstrap` que emiten `port.touched` con la latencia de cada puerto, sin tocar ni el dominio ni la aplicación |

## Arquitectura

```
                 ┌──────────────── ENTRADA · DRIVING ────────────────┐
                 │   REST + SSE        WebSocket          CLI (picocli) │
                 └───────────────┬──────────┬───────────────┬─────────┘
                                 ▼          ▼               ▼
              ┌──────────── APLICACIÓN · PUERTOS IN ─────────────┐
              │ SubmitOrder · CancelOrder · GetOrderBook · Ledger │
              │ Audit · ReplayMarket · ManageChaos · Housekeeping │
              │        ┌──────────── DOMINIO ────────────┐        │
              │        │ OrderBook · PreTradeRiskPolicy   │        │
              │        │ VolatilityCircuitBreaker         │        │
              │        │ DoubleEntryLedger · Account      │        │
              │        │ (0 dependencias de producción)   │        │
              │        └──────────────────────────────────┘        │
              │ PUERTOS OUT: OrderBookRepository · LedgerRepository│
              │ AccountRepository · IdempotencyStore · EventPublisher
              │ MarketDataFeed · TransactionRunner · ClockPort     │
              └───────────────┬──────────┬───────────────┬────────┘
                              ▼          ▼               ▼
                 ┌──────────────── SALIDA · DRIVEN ──────────────────┐
                 │ Memoria │ PostgreSQL (JPA + Flyway) │ Outbox relay │
                 │         Simulador de market makers + caos          │
                 └────────────────────────────────────────────────────┘
          bookaf-bootstrap: cableado, perfiles, trazado de puertos y estáticos
```

| Módulo | Depende de |
|---|---|
| `bookaf-domain` | **nada** (ni Spring, ni Jakarta, ni JPA, ni Jackson) |
| `bookaf-application` | `domain` |
| `bookaf-adapters/bookaf-adapter-in-{rest,ws,cli}` | `application` |
| `bookaf-adapters/bookaf-adapter-out-{persistence-memory,persistence-jpa,market-sim,outbox}` | `application` (nunca otro adaptador) |
| `bookaf-bootstrap` | todos |
| `bookaf-architecture-tests` | ArchUnit vigila las reglas anteriores en cada build |

Decisiones razonadas en [`docs/adr/`](docs/adr):
[0001 Dominio separado de JPA](docs/adr/0001-dominio-separado-de-jpa.md) ·
[0002 Doble partida](docs/adr/0002-contabilidad-doble-partida.md) ·
[0003 Circuit breaker](docs/adr/0003-circuit-breaker-volatilidad.md) ·
[0004 Trazado de puertos](docs/adr/0004-trazado-transparente-de-puertos.md).
El contrato completo está en [`docs/arquitectura.md`](docs/arquitectura.md) y los eventos SSE en [`docs/eventos-sse.md`](docs/eventos-sse.md).

## Arranque

Requisitos: JDK 21 y Maven 3.9. Docker solo hace falta para el perfil `postgres` y los tests con Testcontainers.

```bash
mvn install                       # compila y pasa toda la batería
```

**En memoria** (por defecto, sin Docker, arranca en unos 3 s):
```bash
java -jar bookaf-bootstrap/target/bookaf-bootstrap-0.1.0-SNAPSHOT.jar
# → http://localhost:8080
```

**PostgreSQL con Docker Compose:**
```bash
docker compose up --build         # postgres:17 + BookAF con SPRING_PROFILES_ACTIVE=postgres
```

**CLI** (usa los mismos casos de uso; añade `,postgres` para trabajar sobre la base compartida):
```bash
JAR=bookaf-bootstrap/target/bookaf-bootstrap-0.1.0-SNAPSHOT.jar
java -jar $JAR --spring.profiles.active=cli --spring.main.web-application-type=none book BKAF
java -jar $JAR --spring.profiles.active=cli --spring.main.web-application-type=none submit --account DEMO-1 --ticker BKAF --side BUY --type LIMIT --quantity 10 --price 99.95
java -jar $JAR --spring.profiles.active=cli --spring.main.web-application-type=none replay classpath:replay/sesion-ejemplo.csv
java -jar $JAR --spring.profiles.active=cli --spring.main.web-application-type=none audit
```

## Prueba rápida con curl

```bash
curl -s localhost:8080/api/book/BKAF
curl -si localhost:8080/api/orders -H 'Content-Type: application/json' -H 'Idempotency-Key: demo-1' \
  -d '{"accountId":"DEMO-1","ticker":"BKAF","side":"BUY","type":"MARKET","quantity":50}'
curl -s -X POST localhost:8080/api/chaos/flash-crash -H 'Content-Type: application/json' -d '{"ticker":"NOVA","percent":0.12}'
curl -s localhost:8080/api/ledger/integrity
curl -N localhost:8080/api/events/stream
```

## Verificación

| Batería | Qué garantiza |
|---|---|
| Tests unitarios de dominio | Todos los tipos de orden, riesgo, breaker y ledger, sin Spring y en menos de medio segundo |
| Propiedades con **jqwik** | Tras secuencias aleatorias de órdenes y cancelaciones: ΣDébito = ΣCrédito por activo, `filled + remaining == original`, el libro nunca queda cruzado, las proyecciones coinciden con el ledger y la reserva cubre siempre el gasto |
| **ArchUnit** | Las reglas de dependencia del hexágono |
| **Contract tests** | La misma suite de cada puerto out, ejecutada contra memoria y contra PostgreSQL (Testcontainers) |
| Tests de arranque | Perfiles memory y postgres de extremo a extremo: REST, halt, SSE con trazas e integridad |

`mvn verify` pasa sin Docker: los tests de PostgreSQL (Testcontainers) se saltan solos si no hay daemon y se ejecutan si lo hay (269 tests sin Docker, 305 con él).

---

Proyecto de portfolio de [Pedro Gómez](https://pedrogomez.dev).
