---
version: 1
slug: "trap-src-main-resources-static-index-html-efa59d81"
primary_target: "bookaf-bootstrap/src/main/resources/static/index.html"
related_targets: []
---

# Superficie · Demo de BookAF (`/`)

**Modo:** Operate. Construcción guiada por código, sobre el boceto elegido (`.impeccable/mocks/decision/assigned.html`).

**Audiencia y tarea:** recruiter (30 s: presets, caos y ver al sistema defenderse) y entrevistador técnico (minutos: trazas, latencias, ledger, ProblemDetail). Tarea: lanzar órdenes y caos, y comprobar en vivo que la arquitectura y los invariantes se cumplen.

**Restricciones:** HTML, CSS y ES Modules sin build, servidos por Spring. Tickers ficticios y datos simulados marcados como tales. WCAG 2.2 AA: el verde y el rojo nunca son la única señal. `prefers-reduced-motion`. Español de España. Cifras con `tabular-nums`. Rediseño pedido por el usuario: más minimalista, en la estética de la web de Claude y de la de Jev (typesafe.ai), y que no se parezca a PayAF (fuera el amarillo, las placas condensadas y las chaquetas pesadas). El hexágono se queda, más sobrio. En la primera pantalla, menos información y más aire.

**Decisiones abiertas:** ninguna de superficie.

## Direction contract

THESIS: La traza de cada orden se imprime en una cinta de teletipo continua, y la longitud de cada tramo es su latencia real. Rechaza el terminal oscuro de exchange, el dashboard SaaS de tarjetas y el parqué amarillo anterior.

OWN-WORLD: Suelo marfil #F5F4EE con tinta #141413 (Claude). La cinta y las etiquetas sobre bloques blancos, en salvia #ABBAB9 (Jev). Arcilla #D97757 como única señal: traza activa, foco y casación. Grotesca grande (Schibsted Grotesk) para el precio y los titulares, mono (JetBrains Mono) para toda cifra y sello, y serif itálica (Source Serif 4) solo para los pies explicativos. Retícula de columnas visible en filetes de 1 px, sin sombras, radio 0 y barras de profundidad de 2 px.

STORY: El visitante ve el precio enorme y el libro vivo, pulsa un preset, ve su orden imprimirse en la cinta tramo a tramo con sus ms y encenderse en el hexágono, y la ve casar o ser rechazada con su motivo. Después abre el ledger para comprobar que cuadra y provoca un flash crash.

FIRST VIEWPORT: Una barra de 56 px con la marca, los tickers con su precio, el estado, ΣD − ΣC y la etiqueta «Datos simulados». Debajo, la cinta de 56 px a todo el ancho. Tres columnas: ficha de 360 px con presets y Enviar (la acción primaria), el libro al centro con el precio a unos 120 px, y a la derecha el hexágono a línea con un pie en serif. El ledger, el log, «Cómo funciona» y el caos quedan debajo del pliegue.

FORM: «Cinta de cotizaciones», candidato 5 de 7 de mi lista. seed:835fe2909a066654. Raises: longitud igual a duración exacta (partitura Laban); retícula visible como filetes (espécimen Crouwel); cambios en 2 pasos de 90 ms sin easing (manual con acetatos). Movimiento firma: cada `port.touched` añade a la cinta un tramo de anchura proporcional a sus ms, con su sello, que entra por la derecha y empuja a los demás; el tramo activo va en arcilla y el mismo puerto se enciende en el hexágono.

FINISH: unreviewed and undocumented is unfinished; this build ends with the finish review, the verdict, DESIGN.md, and every shipping raster carrying its provenance
