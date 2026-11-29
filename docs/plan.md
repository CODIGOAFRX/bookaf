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

## Fase 4 · Cierre de deuda y publicación
| # | Tarea | Estado |
|---|---|---|
| 4.1 | Deuda P3: Testcontainers con `disabledWithoutDocker`, cierre del contexto postgres (`@DirtiesContext`, sin la espera de 30 s), importe exacto con BigInt y tope de cantidad, `esDetail` en «Cómo funciona», botón Enviar apilado, barras de profundidad con precios largos y variación tras reconectar | ✅ (269 tests sin Docker, 305 con Docker) |
| 4.2 | Repo público en GitHub (CODIGOAFRX/bookaf) y demo en `pedrogomez.dev/proyecto/bookaf` con Cloudflare Containers (`worker/`) | ✅ (probada en vivo: página, API, SSE y consola sin errores) |

Queda como está: los tests de dominio sin jqwik tardan 0,44 s, por el arranque en frío de JUnit (no llegan a los 300 ms).

## Fase 5 · Rediseño «Cinta de cotizaciones»
| # | Tarea | Estado |
|---|---|---|
| 5.1 | El usuario rechaza «Parqué de corros» (demasiado parecido a PayAF) y pide algo minimalista en la línea de la web de Claude y la de Jev (typesafe.ai). Elige «Cinta de cotizaciones» (seed:835fe2909a066654) en la página de decisión de impeccable | ✅ |
| 5.2 | Rediseño del front: marfil y tinta, la arcilla como única señal, cinta con escala log de latencias, hexágono a línea, retícula de 120 px, primer pliegue aligerado | ✅ (revisión final: dos rondas de arreglos; el último veredicto deja abierta solo la duda de un tramo cortado en el borde derecho, que parece la entrada animada) |
| 5.3 | DESIGN.md y `.impeccable/design.json` reescritos desde el build; redespliegue en Cloudflare | ✅ |

## Fase 6 · Estética Jev (pineada por el usuario)
| # | Tarea | Estado |
|---|---|---|
| 6.1 | El usuario rechaza «Cinta de cotizaciones» porque no se parece al blog de Jev (typesafe.ai). Rehecho por un solo agente (Opus 5.5, esfuerzo alto) con la referencia literal: fondo salvia, navegación en bloques blancos, etiquetas VT323, Inter Tight, lámina FIG. 1 y tarjeta perforada teal como estado de la traza | ✅ (comparación lado a lado, `mvn verify` en verde, desplegado) |
