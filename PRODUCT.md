# Product

<!-- impeccable:product-schema 1 -->

## Platform

web

## Stack

- **Backend**: Java 21, Spring Boot y Maven multimódulo con arquitectura hexagonal estricta. Tiene perfiles `memory` (el de por defecto, sin Docker), `postgres` (Flyway, JPA y Testcontainers) y `cli` (picocli).
- **Frontend**: HTML5, CSS moderno y JavaScript con ES Modules, sin frameworks ni build step. Se sirve como estáticos desde `bookaf-bootstrap/src/main/resources/static`.
- **Tiempo real**: SSE (`/api/events/stream`) para eventos y trazas `port.touched`, y WebSocket para enviar órdenes y transmitir el libro.
- **Despliegue**: `pedrogomez.dev/proyecto/bookaf`. El backend corre como contenedor en un host que admita JVM (el proveedor está por decidir; Fly.io o Render son las opciones). Se enlaza desde el portfolio: la zona pedrogomez.dev está en Cloudflare con proxy, y la vía preferida para apps con WebSocket es una ruta de la zona, no una reescritura de Vercel. **Decisión abierta:** el proveedor concreto del contenedor.

## Users

- **Recruiter (primer contacto, unos 30 s):** abre el enlace desde el portfolio o desde LinkedIn. Tiene que ver al momento que el sistema funciona y es serio, sin leer documentación. Para eso están los presets de 1 clic y el panel de caos.
- **Entrevistador técnico o tech lead (segunda pasada, minutos):** evalúa si el autor diseña a nivel Senior/Staff. Mira el hexágono en vivo con las latencias, la integridad del ledger, los rechazos por riesgo, el circuit breaker, la idempotencia, los errores RFC 9457, y después el repo, los ADRs y los tests.

## Product Purpose

BookAF es una pieza de portfolio de Pedro Gómez: un motor de casación de órdenes con prioridad precio-tiempo (LIMIT, MARKET, IOC, FOK), riesgo pre-trade, circuit breaker de volatilidad estilo LULD y contabilidad de doble partida inmutable. Existe para demostrar en vivo criterio de arquitectura (hexagonal estricta, dominio sin framework) y corrección financiera (aritmética exacta e invariantes verificados con property-based testing).

El éxito tiene dos niveles. El recruiter entiende en menos de un minuto que esto es ingeniería de verdad. El entrevistador técnico encuentra pruebas verificables (trazas, invariantes, tests) que sostienen cada afirmación.

## Positioning

En la misma pantalla se ve **la arquitectura funcionando**. Cada orden ilumina en tiempo real los puertos y adaptadores reales que atraviesa, con su latencia medida, y el ledger demuestra de forma continua que ΣDébito − ΣCrédito = 0. El trazado se hace con decoradores en `bootstrap`, sin contaminar ni el dominio ni la aplicación. La demo es la prueba de lo que afirma el README.

## Operating Context

- Se abre desde el portfolio en escritorio (lo más habitual al revisar candidatos) y también en móvil.
- La sesión es corta y exploratoria: presets → caos → ver cómo reacciona el sistema → leer «Cómo funciona».
- La revisión técnica sigue en GitHub: README, `docs/adr/` y tests.
- El simulador de market makers genera liquidez continua. Los controles de caos (Flash Crash −12 %, ráfaga de 50 órdenes, pausar market makers, restaurar demo) provocan estados extremos a demanda.

## Capabilities and Constraints

- Tipos de orden: LIMIT, MARKET, IOC y FOK, con prioridad precio-tiempo.
- Riesgo pre-trade: poder de compra y tenencia de títulos, límite de exposición por cuenta y bloqueo fat-finger por desviación respecto al último precio.
- Circuit breaker de volatilidad: OPEN → HALTED (enfriamiento) → OPEN.
- Ledger de doble partida inmutable para efectivo, posiciones y comisiones, con verificación de integridad.
- API: importes como strings decimales, `Idempotency-Key`, `X-Request-Id` y errores `application/problem+json`.
- **Tickers ficticios** (por ejemplo, BKAF o NOVA): ningún nombre de empresa real y ningún dato que pueda pasar por real.
- La demo es pública y compartida, así que «Restaurar demo» tiene que devolver un estado limpio.
- Todo el texto visible está en español de España.

## Brand Commitments

- Nombre: **BookAF**.
- Va firmado como proyecto de Pedro Gómez (pedrogomez.dev).
- El texto es en español de España, directo y técnico sin jerga gratuita.

## Evidence on Hand

- No hay ningún activo previo. No se pueden inventar métricas de rendimiento (órdenes/segundo, latencias de referencia) ni usuarios, clientes o testimonios. Las cifras que se muestren tienen que salir de mediciones reales del propio sistema.

## Product Principles

1. **Toda afirmación es verificable en vivo.** Si el README dice algo, la demo lo enseña ocurriendo.
2. **Primero se entiende, después se profundiza.** Un clic produce un resultado visible, y el detalle técnico está a un paso, sin estorbar.
3. **La corrección es visible.** Los invariantes (ledger cuadrado, libro sin cruzar, cantidades conservadas) están siempre a la vista, no escondidos en los tests.
4. **El caos es una función.** Romper el sistema a propósito y verlo defenderse es el momento central de la demo.

## Accessibility & Inclusion

- WCAG 2.2 AA: el verde y el rojo de bids y asks no son la única señal (también hay posición, etiqueta y signo).
- Se respeta `prefers-reduced-motion` en los destellos y en la animación del hexágono.
- El log de eventos y el libro en vivo no deben saturar los lectores de pantalla: regiones `aria-live` moderadas y un control de pausa.
