---
version: 1
slug: "trap-src-main-resources-static-index-html-efa59d81"
primary_target: "bookaf-bootstrap/src/main/resources/static/index.html"
related_targets: []
---

# Superficie · Demo de BookAF (`/`)

**Modo:** Operate. Construcción guiada por código.

**Audiencia y tarea:** recruiter (30 s: presets, caos y ver al sistema defenderse) y entrevistador técnico (minutos: trazas, latencias, ledger, ProblemDetail). Tarea: lanzar órdenes y caos, y comprobar en vivo que la arquitectura y los invariantes se cumplen.

**Restricciones:** HTML, CSS y ES Modules sin build, servidos por Spring. Tickers ficticios y datos simulados marcados como tales. WCAG 2.2 AA: el verde y el rojo nunca son la única señal. `prefers-reduced-motion`. Español de España. Cifras con `tabular-nums`.

**Decisiones abiertas:** ninguna de superficie.

## Direction contract

THESIS: Cada orden entra en el corro y baja escalón a escalón hasta el dominio, y cada escalón deja sellada su hora. La pantalla demuestra la arquitectura en lugar de explicarla. Rechaza el terminal oscuro de exchange con verde neón y el dashboard SaaS de tarjetas.

OWN-WORLD: Suelo de parqué claro, gris cálido (#EDEBE6), con tinta casi negra (#16181D). El amarillo del personal de bolsa (#F2C230) es el color del sistema: trazas, foco y estado del motor. Cada cuenta lleva su chaqueta en color plano: DEMO-1 azul real (#1F4FBF), MM-1 verde (#2E8B57), MM-2 granate, CHAOS-1 rojo (#C8372D). Siglas en versalita condensada como placas. Sellos de reloj fechador (secuencia + hh:mm:ss.mmm) en cada orden y cada asiento. Filetes finos y sin sombras blandas.

STORY: El visitante ve un mercado vivo, pulsa un preset, mira cómo su orden atraviesa el corro con las latencias, la ve casar o ser rechazada con su motivo real y comprueba que el ledger sigue cuadrando. Después provoca un flash crash, ve saltar el breaker y restaura la demo.

FIRST VIEWPORT: La barra superior lleva la marca BookAF, las pestañas de ticker BKAF/NOVA/ORBX con su precio, el estado OPEN/HALTED, la placa de integridad `ΣD − ΣC = 0.00` y el adaptador activo. Debajo hay tres columnas. A la izquierda (unos 320 px), la ficha de orden con los cinco presets encima, que son la acción primaria, y la placa de chaqueta de DEMO-1. En el centro, el libro de órdenes con la escalera bid/ask, spread y último precio. A la derecha, el corro, con la traza en curso y sus ms. La franja inferior tiene pestañas para el ledger, el log SSE y «Cómo funciona», y el caos queda junto a la ficha.

FORM: «Parqué de corros», candidato 3 de 7 en mi lista ordenada. seed:3fdcfb37a3045d9c. Raises: rampa fija de profundidad (atlas estelar); afirmación junto a su prueba en vivo (marketing monocromo); siguiente paso del recorrido preparado (feed vertical); el ticker re-encuadra toda la pantalla (espécimen variable). Movimiento firma: el hexágono como corro escalonado de anillos concéntricos (ENTRADA → PUERTOS → DOMINIO → SALIDA), donde cada `port.touched` enciende su escalón en amarillo y estampa su ms. Movimiento: un descenso orquestado por traza y un destello breve del nivel que casa.

FINISH: unreviewed and undocumented is unfinished; this build ends with the finish review, the verdict, DESIGN.md, and every shipping raster carrying its provenance
