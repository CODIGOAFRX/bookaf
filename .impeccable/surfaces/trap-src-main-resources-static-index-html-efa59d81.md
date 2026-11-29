---
version: 1
slug: "trap-src-main-resources-static-index-html-efa59d81"
primary_target: "bookaf-bootstrap/src/main/resources/static/index.html"
related_targets: []
---

# Superficie · Demo de BookAF (`/`)

**Modo:** Operate. Construcción guiada por código, pineada a la referencia (`.impeccable/reference/jev-blog-full.png`).

**Audiencia y tarea:** recruiter (30 s: presets, caos y ver al sistema defenderse) y entrevistador técnico (minutos: trazas, latencias, ledger, ProblemDetail). Tarea: lanzar órdenes y caos, y comprobar en vivo que la arquitectura y los invariantes se cumplen.

**Restricciones:** HTML, CSS y ES Modules sin build, servidos por Spring. Tickers ficticios y datos simulados marcados como tales. WCAG 2.2 AA: el verde y el rojo nunca son la única señal. `prefers-reduced-motion`. Español de España. Cifras con `tabular-nums`. Rediseño pedido por el usuario: que se parezca de verdad, a simple vista, al blog de Jev de TypeSafe (pin literal), y que no se parezca a PayAF (fuera el amarillo, las placas condensadas y las chaquetas pesadas). El hexágono se queda, más sobrio. En la primera pantalla, menos información y más aire.

**Decisiones abiertas:** ninguna de superficie.

## Direction contract

THESIS: BookAF es de la misma familia visual que el blog de Jev de TypeSafe: un pin literal, no una inspiración. La traza de cada orden se perfora en una tarjeta IBM teal colocada sobre la lámina de patente de su arquitectura hexagonal. Rechaza el marfil con arcilla de «Cinta de cotizaciones», el terminal oscuro de exchange y el dashboard SaaS de tarjetas.

OWN-WORLD: Salvia #ABBAB9 en toda la página. Bloques blancos #FEFEFE sueltos, separados 5 px y pegados al borde superior, con la acción en negro #1E1E1E. Texto #1E1E1E, titulares #3D3D3D y secundario rgba(30,30,30,.86). Inter Tight (por Die Grotesk) para el display a 150 px y 0,8, el H2 a 64 px y el cuerpo a 17 px. VT323 (por LisaTerminal) para las etiquetas oscuras y de contorno, y para la tinta de la tarjeta. JetBrains Mono 300 a 12 px para los metadatos. Lámina mitad #282A29 con línea clara y mitad salvia con línea oscura; tarjeta teal #0AA99B. Tablas de blog con cabecera rgba(153,153,153,.1) a 12 px, y paneles oscuros #2A2A2A. Sin serif, sin sombras, radio 0. El teal es el único acento (#004E47 cuando es texto).

STORY: El visitante reconoce el mundo del blog de Jev: bloques blancos, salvia y la lámina con la tarjeta teal. Pulsa un preset y ve cómo su orden enciende las piezas de la «FIG. 1» y perfora la tarjeta columna a columna, con los ms impresos arriba. Después baja al precio gigante y al libro, comprueba el ledger en su panel oscuro y lee «Cómo funciona» como un artículo.

FIRST VIEWPORT: Navegación en bloques: «BookAF» y «pedrogomez.dev» a la izquierda; BKAF, NOVA y ORBX con su precio en el centro; a la derecha «ΣD − ΣC», «Cómo funciona» y «Ver código» en negro. Debajo, a 76 px, un carril de 340 px con la ficha (presets 1–5 y Enviar) y la lámina de 1000 × 640 con la tarjeta perforada. Al final del pliegue, la etiqueta «Traza · hexágono» y el pie.

FORM: seed: none (pinned) — «la web de jev me gusta… https://typesafe.ai/blog/introducing-system-one-models-and-jev». Raises: lámina de patente con números de referencia y «FIG. 1»; tarjeta perforada IBM como estado real; etiqueta de terminal sobre bloque. Movimiento firma: cada `port.touched` enciende su pieza en la lámina y abre un agujero en la columna con su número de referencia (fila = cifras de la latencia en µs, zona 11 = error, zona 12 = varias llamadas). Los agujeros dejan ver la lámina de debajo.

FINISH: unreviewed and undocumented is unfinished; this build ends with the finish review, the verdict, DESIGN.md, and every shipping raster carrying its provenance
