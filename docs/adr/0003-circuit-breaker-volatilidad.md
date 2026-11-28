# ADR 0003 · Circuit breaker de volatilidad con banda de precio (estilo LULD)

- **Estado:** aceptado
- **Fecha:** 2026-11-28

## Contexto
Una orden agresiva grande, o una cascada de ellas (flash crash), puede barrer el libro y ejecutar a precios absurdos. Si solo se detecta *a posteriori* («el precio ha caído un 12 %, paramos»), las ejecuciones dañinas ya han ocurrido.

## Decisión
- Cada `OrderBook` tiene su propio `VolatilityCircuitBreaker`, que guarda una ventana deslizante de precios (30 s por defecto). La **referencia** es el precio más antiguo de la ventana, y la **banda** es `referencia ± 10 %`, redondeada hacia dentro al tick.
- La banda se aplica **durante el casado**, antes de cada ejecución: si el siguiente *maker* está fuera de banda, el motor se detiene, el valor pasa a `HALTED` durante el periodo de enfriamiento (15 s) y el resto de la orden agresora se cancela con `PRICE_BAND`. Ninguna ejecución sale nunca fuera de banda.
- Con el valor en `HALTED` se rechazan las órdenes nuevas (`409 MARKET_HALTED`). Al vencer el enfriamiento se reanuda solo: se vacía la ventana y la referencia pasa a ser el último precio.
- El tiempo llega siempre como parámetro (`Instant now`, a través de `ClockPort`), así que el breaker es determinista y se prueba sin `sleep`.
- El estado del breaker no se persiste, porque es protección de sesión y no un hecho contable. Si el proceso se reinicia, el valor arranca en `OPEN`.

## Consecuencias
- ➕ El «Flash Crash −12 %» de la demo queda contenido en −10 %, se ve en el libro y se puede verificar en el ledger.
- ➖ Una orden GTC agresiva que choca con la banda no deja su resto en el libro, sino que se cancela. Es una decisión deliberada para que el libro nunca quede cruzado tras un halt.
