# ADR 0004 · Trazado transparente de puertos con proxies en bootstrap

- **Estado:** aceptado
- **Fecha:** 2026-11-28

## Contexto
La demo quiere enseñar la arquitectura hexagonal **funcionando**: qué adaptador entra, qué puerto se toca y cuánto tarda cada uno. Si se instrumenta dentro de los servicios, la aplicación acaba llena de código de observabilidad, y si se instrumenta en el dominio, se rompe la regla de cero dependencias.

## Decisión
- `bookaf-bootstrap` envuelve **cada bean de puerto** (`port.in` y `port.out`) en un proxy dinámico del JDK (`PortTracer`). Mide con `System.nanoTime()` y emite eventos `port.touched` con `{traceId, step, layer, port, method, adapter, startedAtMs, durationMs, outcome}`.
- El `traceId` es el `X-Request-Id` (lo pone un filtro servlet), el id del mensaje WebSocket o uno generado. Se propaga con un `ThreadLocal` que vive en bootstrap. El sequencer de un único escritor hace que cada comando se ejecute de principio a fin en un solo hilo.
- Al cerrar el puerto de entrada raíz se emite `trace.completed`, donde `domainMs = total − Σ puertos out` es el tiempo pasado en lógica pura.
- La telemetría va directa al `EventHub` y no al outbox, porque es efímera y no forma parte de la transacción.
- Las trazas del simulador de market makers se muestrean (1 de cada 20) para no saturar el SSE.

## Consecuencias
- ➕ Ni `domain` ni `application` saben que se les traza, y ArchUnit lo sigue garantizando.
- ➕ El hexágono en vivo muestra el adaptador real que hay detrás de cada puerto (`InMemoryLedgerRepository` o `JpaLedgerRepository`), así que el cambio de perfil se ve en pantalla.
- ➖ Los proxies JDK exigen interfaces, algo que los puertos ya cumplen. El sobrecoste por llamada es de microsegundos, despreciable frente a la E/S.
