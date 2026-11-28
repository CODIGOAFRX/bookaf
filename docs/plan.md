# BookAF · Plan de iteraciones

Lo mantiene el orquestador. Estados posibles: ⬜ pendiente · 🔧 en curso (developer) · 🧪 en verificación (tester) · ✅ verde.
El contrato que manda es [arquitectura.md](arquitectura.md).

## Fase 0 · Entorno ✅
- ✅ Skills, plugins y subagentes instalados; `CLAUDE.md` y `PRODUCT.md` escritos.
- ✅ Esqueleto Maven multimódulo, con todas las dependencias resueltas (Boot 4.2.0, jqwik 1.10.2, ArchUnit 1.5.1, Testcontainers 2).

## Fase 1 · Backend
| # | Tarea | Módulo | Estado |
|---|---|---|---|
| 1.1 | Value objects, `Order`, `OrderBook` (LIMIT/MARKET/IOC/FOK, precio-tiempo, banda LULD), `VolatilityCircuitBreaker`, `Account`, `PreTradeRiskPolicy`, `DoubleEntryLedger` + `TradeSettlement`, eventos | domain | ✅ (39 tests) |
| 1.2 | Puertos `in`/`out`, `OrderService`, `QueryService`, `ChaosService`, `ReplayService`, `EventHub`, `DemoSeed`, más contract tests abstractos en el test-jar | application | ✅ |
| 1.3 | Tests del dominio, propiedades con jqwik y ArchUnit | domain, architecture-tests | ✅ tras el ciclo ROJO → arreglo (98 + 45 tests, 8 reglas ArchUnit) |
| 1.4 | Persistencia en memoria + contract tests | out-persistence-memory | ✅ (40) |
| 1.5 | JPA + Flyway + outbox, contract tests con Testcontainers | out-persistence-jpa, out-outbox | ✅ (43 + 7; vuelven a pasar con el dominio nuevo, y `cancel_reason` es VARCHAR sin lista, así que no hace falta V2) |
| 1.3b | Arreglos del tester: comisión FLOOR, MARKET con protección, STP | domain, application | ✅ |
| 1.6 | Market sim, REST + SSE + ProblemDetail, WS, CLI | adapters | ✅ (7 + 12 + 7 + 26) |
| 1.7 | Bootstrap: wiring, perfiles, `PortTracer`, `docker-compose.yml`, flash crash con stub quote y housekeeping | bootstrap, application | ✅ (303 tests; build completo verificado por el orquestador) · deuda: hilo no daemon en los tests de bootstrap (+30 s) |

## Fase 2 · Frontend
| # | Tarea | Estado |
|---|---|---|
| 2.0 | Referencia visual: **ninguna** (respuesta del usuario); la dirección sale de impeccable y taste-skill | ✅ |
| 2.1 | Dirección visual: el usuario eligió **«Parqué de corros»** (seed:3fdcfb37a3045d9c); contrato en `.impeccable/surfaces/` | ✅ |
| 2.2 | Hexágono en vivo, order book, lanzador y presets, caos, ledger, log SSE y «Cómo funciona» | ✅ |

## Fase 3 · Verificación y documentación
| # | Tarea | Estado |
|---|---|---|
| 3.1 | QA de UI: playwright-cli, break-ui, review-animations y `/impeccable audit`, más la revisión final de impeccable | ✅ (audit 13/20 → arreglados los 3 P1 y los 4 P2; el tester dio VERDE en los 8 puntos y en la regresión; 254 tests sin Docker) |
| 3.2 | ADRs 0001–0004 + README | ✅ (capturas en `docs/img/`) |

## Deuda abierta (P3, no bloquea)
- `mvn verify` falla sin Docker: `PostgresTestSupport` arranca el contenedor en un bloque `static`. Hay que usar `@Testcontainers(disabledWithoutDocker = true)` o un perfil de Maven. Los contract tests de PostgreSQL no se han vuelto a ejecutar en esta ronda.
- `ticket.js:63` calcula el importe estimado con `Number`, y pierde precisión por encima de ~9·10¹³ €. `readForm` no limita la cantidad.
- `como.js:58`: falta pasar el detalle del rechazo por `esDetail` («101050.50 EUR»).
- Detalles de maquetación: el «·» del botón Enviar queda al principio de la segunda línea, el «·» de «datos de las …» queda colgando en el corro, el placeholder «precio de mercado» se corta a 1440 px y la barra de profundidad se monta sobre precios de 13 caracteres.
- `book.js:105`: tras reiniciar el servidor, la variación se calcula contra el precio que el cliente tenía antes.
- Los tests unitarios del dominio tardan unos 440 ms (el objetivo es 300 ms). Además hay un hilo no daemon en los tests de bootstrap (+30 s).
