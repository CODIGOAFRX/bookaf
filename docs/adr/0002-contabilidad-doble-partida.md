# ADR 0002 · Contabilidad de doble partida inmutable y encadenada

- **Estado:** aceptado
- **Fecha:** 2026-11-28

## Contexto
Mover dinero y títulos actualizando campos de saldo (`balance = balance - x`) no deja rastro y no permite demostrar que el sistema no ha creado ni destruido valor. En un entorno regulado, cada movimiento tiene que poder auditarse.

## Decisión
- Todo cambio de efectivo, posiciones o comisiones es un **asiento** (`JournalEntry`) con varios apuntes (`Posting`). El constructor rechaza cualquier asiento en el que, **para algún activo** (EUR o cada ticker), ΣDÉBITO ≠ ΣCRÉDITO. El ledger es multi-activo: los títulos cuadran en títulos y el efectivo en euros.
- Convención: el DÉBITO aumenta el saldo de la cuenta del titular y el CRÉDITO lo disminuye. Una ejecución de `q` títulos a precio `p` con comisión `f` por lado se asienta así:
  - EUR: comprador CRÉDITO `p·q + f`; vendedor DÉBITO `p·q − f`; casa DÉBITO `2f`.
  - Ticker: comprador DÉBITO `q`; vendedor CRÉDITO `q`.
- Los saldos iniciales también entran por asientos de depósito contra `SYSTEM:EQUITY`, así que el ledger cuadra desde el asiento 1.
- El ledger solo admite añadir asientos. Cada uno guarda `hash = SHA-256(hash anterior + contenido canónico)`, y `verify()` recalcula la cadena y los totales. En PostgreSQL, un trigger prohíbe `UPDATE` y `DELETE` sobre `ledger_entries` y `ledger_postings`.
- Las cuentas (`Account`) son una **proyección**: sus saldos solo cambian al aplicar los apuntes de un asiento.
- La aritmética es exacta con `BigDecimal`, con escala 2 para el dinero.
- La comisión real de **cada trade** se redondea con **FLOOR** (a favor del cliente) y la comisión máxima que reserva el riesgo, con **CEILING** sobre el total de la orden. Así Σ floor(fee_i) ≤ ceil(Σ fee_i), y la reserva cubre siempre el gasto aunque la orden se trocee en varios trades o se recalcule la reserva de lo pendiente (ceil(a+b) ≥ floor(a) + ceil(b)). Con HALF_EVEN por trade, tres trades de 0,5555 € cobraban 1,68 € frente a 1,67 € reservados.

## Consecuencias
- ➕ La UI puede mostrar `SUM(DÉBITO) − SUM(CRÉDITO) = 0.00` como un dato **calculado**, no como un texto fijo. jqwik lo comprueba tras secuencias aleatorias de órdenes y cancelaciones.
- ➕ Si alguien manipula un asiento, `verify()` lo detecta e indica la primera secuencia rota.
- ➖ «Restaurar demo» necesita borrar el ledger. Se hace con `TRUNCATE`, que no dispara los triggers de fila, y es una operación exclusiva de la demo.
