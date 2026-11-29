---
name: BookAF
description: Motor de órdenes en vivo con la estética del blog de Jev (TypeSafe), donde cada orden perfora su traza en una tarjeta teal sobre la lámina de patente de su arquitectura hexagonal.
colors:
  salvia: "#ABBAB9"
  blanco: "#FEFEFE"
  tinta: "#1E1E1E"
  tinta-86: "rgb(30 30 30 / .86)"
  titular: "#3D3D3D"
  lamina: "#282A29"
  grafico: "#2A2A2A"
  linea-clara: "#C9D2D1"
  sobre-oscuro: "#DDE3E2"
  sobre-oscuro-2: "#A3ADAC"
  teal: "#0AA99B"
  teal-oscuro: "#00695F"
  teal-texto: "#004E47"
  fallo: "#7F1D14"
  fallo-claro: "#FF9B8C"
  filete-t: "rgb(153 153 153 / .45)"
  cab-t: "#A9B7B6"
  j-demo1: "#D6409F"
  j-demo2: "#5A6463"
  j-demo3: "#8B7F66"
  j-mm1: "#0AA99B"
  j-mm2: "#F2992E"
  j-chaos: "#7F1D14"
  j-house: "#3D3D3D"
  j-system: "#FEFEFE"
  j-mixto: "transparent"
typography:
  display:
    fontFamily: "Inter Tight, Helvetica Neue, Arial, sans-serif"
    fontSize: "150px"
    fontWeight: 550
    lineHeight: 0.8
    letterSpacing: "-0.01em"
    fontFeature: "\"tnum\" 1"
  headline:
    fontFamily: "Inter Tight, Helvetica Neue, Arial, sans-serif"
    fontSize: "64px"
    fontWeight: 400
    lineHeight: 0.9
    letterSpacing: "0.02em"
  nav:
    fontFamily: "Inter Tight, Helvetica Neue, Arial, sans-serif"
    fontSize: "18px"
    fontWeight: 500
    lineHeight: 1
    letterSpacing: "0.03em"
  title:
    fontFamily: "Inter Tight, Helvetica Neue, Arial, sans-serif"
    fontSize: "16px"
    fontWeight: 600
    lineHeight: 1.2
  body:
    fontFamily: "Inter Tight, Helvetica Neue, Arial, sans-serif"
    fontSize: "17px"
    fontWeight: 400
    lineHeight: 1.3
    letterSpacing: "0.01em"
    fontFeature: "\"tnum\" 1"
  table:
    fontFamily: "Inter Tight, Helvetica Neue, Arial, sans-serif"
    fontSize: "12px"
    fontWeight: 700
    lineHeight: 1.2
  pixel:
    fontFamily: "VT323, ui-monospace, monospace"
    fontSize: "24px"
    fontWeight: 400
    lineHeight: 1
    letterSpacing: "0.01em"
  pixel-small:
    fontFamily: "VT323, ui-monospace, monospace"
    fontSize: "18px"
    fontWeight: 400
    lineHeight: 1
  meta:
    fontFamily: "JetBrains Mono, ui-monospace, monospace"
    fontSize: "12px"
    fontWeight: 300
    lineHeight: 1.4
rounded:
  none: "0px"
spacing:
  hueco: "5px"
  xs: "4px"
  sm: "8px"
  md: "12px"
  lg: "18px"
  pad: "30px"
  pad-tableta: "20px"
  pad-movil: "16px"
  bloque: "36px"
  control: "40px"
  tactil: "44px"
  carril: "340px"
  columna-lectura: "820px"
components:
  nav-block:
    backgroundColor: "{colors.blanco}"
    textColor: "{colors.tinta}"
    typography: "{typography.nav}"
    rounded: "{rounded.none}"
    padding: "0 5px"
    height: "36px"
  nav-block-cta:
    backgroundColor: "{colors.tinta}"
    textColor: "{colors.blanco}"
    typography: "{typography.nav}"
    rounded: "{rounded.none}"
    padding: "0 5px"
    height: "36px"
  tag-dark:
    backgroundColor: "{colors.tinta-86}"
    textColor: "{colors.salvia}"
    typography: "{typography.pixel}"
    padding: "2px 6px 4px"
  tag-outline:
    backgroundColor: "transparent"
    textColor: "{colors.tinta}"
    typography: "{typography.pixel-small}"
    padding: "1px 6px 3px"
  button-primary:
    backgroundColor: "{colors.tinta}"
    textColor: "{colors.blanco}"
    typography: "{typography.nav}"
    rounded: "{rounded.none}"
    padding: "6px 12px"
    height: "52px"
  button-primary-hover:
    backgroundColor: "{colors.titular}"
    textColor: "{colors.blanco}"
  preset:
    backgroundColor: "{colors.blanco}"
    textColor: "{colors.tinta}"
    typography: "{typography.body}"
    rounded: "{rounded.none}"
    height: "40px"
  preset-hover:
    backgroundColor: "{colors.tinta}"
    textColor: "{colors.blanco}"
  button-ghost:
    backgroundColor: "transparent"
    textColor: "{colors.tinta}"
    rounded: "{rounded.none}"
    padding: "0 10px"
    height: "40px"
  input:
    backgroundColor: "{colors.blanco}"
    textColor: "{colors.tinta}"
    typography: "{typography.body}"
    rounded: "{rounded.none}"
    padding: "0 10px"
    height: "40px"
  segmented-checked:
    backgroundColor: "{colors.tinta}"
    textColor: "{colors.blanco}"
    rounded: "{rounded.none}"
    height: "40px"
  tab-active:
    backgroundColor: "{colors.tinta}"
    textColor: "{colors.blanco}"
    typography: "{typography.nav}"
    height: "36px"
  table-header:
    backgroundColor: "{colors.cab-t}"
    textColor: "{colors.tinta}"
    typography: "{typography.table}"
    padding: "10px"
  punch-card:
    backgroundColor: "{colors.teal}"
    textColor: "{colors.tinta}"
    typography: "{typography.pixel}"
  plate-dark-half:
    backgroundColor: "{colors.lamina}"
    textColor: "{colors.linea-clara}"
  data-panel:
    backgroundColor: "{colors.grafico}"
    textColor: "{colors.sobre-oscuro}"
    padding: "16px"
---

# Design System: BookAF

## Overview

**Creative North Star: "La lámina y la tarjeta perforada"**

BookAF pertenece a la familia visual del blog de Jev de TypeSafe (typesafe.ai/blog/introducing-system-one-models-and-jev). No es una inspiración, es un pin: si se ponen las dos páginas juntas, tienen que parecer de la misma casa. Toda la página va sobre salvia. La navegación son bloques blancos sueltos pegados al borde superior, con la acción en un bloque negro. Las categorías son etiquetas de terminal pixelada, y el titular es enorme, en una grotesca gris.

La pieza central es una lámina de patente: la arquitectura hexagonal dibujada a línea como «FIG. 1», con números de referencia y líneas guía, la mitad izquierda oscura y la derecha salvia. Encima va una tarjeta perforada IBM en teal, que no es un adorno: es el estado de la traza. Cada `port.touched` perfora la columna de su pieza, en la fila que marca el número de cifras de su latencia en microsegundos. Los agujeros son agujeros de verdad (una máscara SVG) y dejan ver la lámina de debajo.

Como herramienta, añade lo que el blog no tiene: la ficha de orden en un carril de 340 px a la izquierda de la lámina, el precio como titular, el libro y el ledger como tablas de blog, y «Cómo funciona» escrito como un artículo.

**Key Characteristics:**
- Salvia #ABBAB9 como suelo de toda la página, no como acento.
- Bloques blancos sueltos con huecos de 5 px; la acción, en un bloque negro.
- Etiquetas en VT323: oscuras (tinta al 86 % con texto salvia) o de contorno (filete de 1 px).
- Titulares en Inter Tight gris #3D3D3D: el precio a 150 px con interlineado de 0,8 y el H2 del artículo a 64 px.
- La lámina de patente con la tarjeta perforada teal como pieza central y estado de la traza.
- Tablas del blog: borde fino, cabecera velada a 12 px en negrita y filas separadas por filetes.
- Paneles oscuros #2A2A2A para los datos densos (integridad y log), como los gráficos del blog.
- Sin serif, sin sombras de elevación, radio 0. El teal es el único acento.

## Colors

La paleta es la del blog: salvia, blanco de bloque, casi negro y gris de titular, más el teal de la tarjeta perforada como único acento.

### Primary
- **Teal** (`teal`, #0AA99B): la tarjeta perforada, el puerto encendido de la lámina, el dominio activo, el destello de una casación y la placa «Integridad verificada». Sobre él el texto va en tinta (5,7:1). Sobre salvia solo llega a 1,5:1, así que nunca se usa como texto ni como línea fina sobre salvia.
- **Teal oscuro** (`teal-oscuro`, #00695F): el acento como gráfico sobre salvia. Cables encendidos de la mitad salvia, barras de profundidad de compra y puntos de estado activos (3,3:1, el mínimo para un gráfico).
- **Teal de texto** (`teal-texto`, #004E47): el acento cuando hay que leerlo. Foco, subrayado del valor elegido y casillas (4,8:1 sobre salvia y 9,6:1 sobre blanco).

### Neutral
- **Salvia** (`salvia`, #ABBAB9): el suelo de toda la página y la mitad clara de la lámina. También es el texto de las etiquetas oscuras.
- **Blanco** (`blanco`, #FEFEFE): los bloques. Navegación, presets, segmentado, campos, botones de caos, pestañas, respuestas de la API y tarjetas de caos.
- **Tinta** (`tinta`, #1E1E1E): el texto principal (8,3:1 sobre salvia y 18:1 sobre blanco), el bloque de la acción («Ver código», «Enviar compra»), la opción elegida y los filetes fuertes.
- **Tinta al 86 %** (`tinta-86`): el texto secundario (6,3:1 sobre salvia) y el fondo de las etiquetas oscuras.
- **Titular** (`titular`, #3D3D3D): el precio gigante y el H2 del artículo (5,4:1 sobre salvia). También el hover de los bloques negros.
- **Lámina** (`lamina`, #282A29): la mitad oscura de la lámina. **Línea clara** (`linea-clara`, #C9D2D1): la figura sobre esa mitad (9,3:1).
- **Gráfico** (`grafico`, #2A2A2A): los paneles oscuros de integridad y log. Su texto es **sobre oscuro** (#DDE3E2, 12:1) y el secundario, **sobre oscuro 2** (#A3ADAC, 6,5:1).
- **Filete de tabla** (`filete-t`) y **cabecera de tabla** (`cab-t`): el borde y las filas de las tablas, y la cabecera. La cabecera es el `rgba(153,153,153,.1)` del blog ya mezclado sobre salvia, opaco para poder fijarla. El filete va al 45 % en vez del 25 % del blog para que se vea con cifras.

### Estado
- **Fallo** (`fallo`, #7F1D14): rechazos, errores de campo, desconexión y mercado detenido (5,0:1 sobre salvia y 10,4:1 sobre blanco). Siempre con el motivo escrito; en las placas va de relleno con texto blanco.
- **Fallo claro** (`fallo-claro`, #FF9B8C): el fallo sobre la mitad oscura de la lámina y sobre los paneles oscuros (8,2:1).

### Cuentas
- **Puntos de cuenta** (`j-*`): un cuadrado de 7 px con los colores del gráfico del blog: magenta para DEMO-1, teal para MM-1, naranja para MM-2 y rojo para CHAOS-1, más grises. Siempre con el nombre de la cuenta al lado.

### Named Rules
**The Salvia Es Suelo Rule.** La salvia es el fondo de todo. No marca nada: un estado activo es teal, tinta o blanco.

**The Un Solo Acento Rule.** El teal es el único color que no es neutro, aparte de los puntos de cuenta y el fallo. Significa «esto lo ha tocado la traza» o «esto está bien».

**The Fallo Con Nombre Rule.** El rojo de fallo nunca va solo: siempre acompaña al motivo escrito (FAT_FINGER, MARKET_HALTED…).

## Typography

**Display / cuerpo:** Inter Tight (OFL), en lugar de Die Grotesk C, que es de pago. Se compararon ocho grotescas libres junto a la captura del titular del blog: Inter Tight, Instrument Sans, Hanken Grotesk, Geist, Host Grotesk, Archivo, Funnel Sans y Albert Sans. Inter Tight a 550 es la que más se acerca en proporción algo condensada, terminaciones rectas, «&», «J» y «g».
**Etiquetas de terminal:** VT323 (OFL), en lugar de LisaTerminal Paper. Se comparó con Departure Mono, DotGothic16, Pixelify Sans, Silkscreen, Tiny5, Micro 5, Jersey 10, Workbench y Sixtyfour. VT323 es la única con el mismo píxel alto de terminal, el trazo fino y la caja estrecha. Departure Mono es demasiado ancha y pesada.
**Metadatos:** JetBrains Mono 300, como en el blog.

Las tres se sirven autoalojadas en WOFF2 (latin y latin-ext). Las cifras son tabulares en toda la página.

### Hierarchy
- **Display** (550, 150 px, 0,8): el último precio, centrado, en #3D3D3D. Baja con una fórmula de contenedor para caber siempre.
- **Headline** (400, 64 px, 0,9, +0,02em): el H2 «Cómo funciona», con `clamp()` hasta 40 px en móvil.
- **Nav** (500, 18 px, +0,03em): bloques de navegación, pestañas y la acción primaria.
- **Body** (400, 17 px, 1,3): interfaz, pies y párrafos.
- **Title** (600, 16 px): títulos de las afirmaciones del artículo.
- **Table** (700, 12 px): cabeceras de tabla, como en el blog.
- **Pixel** (VT323, 24 px; 18–21 px en contorno): etiquetas oscuras, placas de estado, números de los presets y toda la tinta de la tarjeta.
- **Meta** (JetBrains Mono 300, 12 px): sellos de hora, identificadores, hashes, el log y los ms de la lámina.

### Named Rules
**The Sin Serif Rule.** El blog no tiene serif, así que BookAF tampoco.

**The Terminal Es Etiqueta Rule.** VT323 solo etiqueta: categorías, estados, números de referencia y la tinta de la tarjeta. No se usa nunca para párrafos ni para cifras de tabla.

## Layout

- **Escritorio (≥1200 px):** márgenes de 30 px. Carril de 340 px y columna principal flexible, separados por 40 px. Primera fila: la ficha y la lámina (1000 × 640 a 1440 px). Segunda fila: el panel de caos frente al titular (etiquetas oscuras, precio a 150 px y etiquetas de contorno) y el libro en una tabla de hasta 800 px. Debajo, la auditoría en pestañas en la columna principal. La navegación es pegajosa y deja pasar el clic por los huecos.
- **Tableta (900–1199 px):** carril de 300 px. La navegación pasa a varias filas y deja de ser pegajosa. La lámina se recorta a la tarjeta y al dominio (viewBox 290 0 440 640), con la escalera de pasos al lado.
- **Móvil (<900 px):** una columna por orden de tarea: ficha, lámina recortada con la escalera debajo, titular y libro, caos y auditoría. Los controles táctiles miden al menos 44 px.

### Named Rules
**The Bloques Sueltos Rule.** Los bloques se separan con huecos de 5 px y no llevan sombra ni borde. Se agrupan por proximidad.

## Elevation & Depth

El sistema es plano. La jerarquía se hace con superficies: salvia, bloque blanco, bloque negro y panel oscuro. No hay sombras de elevación. Los únicos `box-shadow` del build son anillos interiores que hacen de borde (campos con error, caos armado, puntos de cuenta). La profundidad del libro son barras de 2 px: teal oscuro en compras y tinta al 50 % en ventas.

## Shapes

Radio 0 en todo. Los agujeros de la tarjeta son rectángulos de 10 × 23 con un radio de 1,5, como los de una tarjeta IBM. La figura de la lámina es un dibujo a línea de 1 px, con anillos hexagonales (el de puertos discontinuo), piezas rectangulares, números de referencia en Inter Tight 300 con líneas guía curvas, la flecha de la petición y «FIG. 1» en vertical.

## Components

### Navegación
Bloques blancos de 36 px, 5 px de relleno lateral, Inter Tight 500 a 18 px. Marca y pedrogomez.dev a la izquierda; los valores (BKAF, NOVA, ORBX con su precio) en el centro, con un subrayado teal de 3 px en el elegido; a la derecha, ΣD − ΣC, «Cómo funciona» con icono y «Ver código» en negro. Al pasar el puntero, el bloque se invierte a negro; al pulsarlo encoge a `scale(.97)`.

### Etiquetas
- **Oscura:** tinta al 86 % con texto salvia en VT323 a 24 px, con un relleno de 2·6·4 px. Se usa en los títulos de sección, «Datos simulados» y las placas de estado de la respuesta.
- **De contorno:** filete de tinta de 1 px y VT323 a 18–20 px. Se usa en la fase, la conexión, los market makers, el último trade, la variación y el adaptador.
- **Detenido o fallo:** relleno de fallo con texto blanco.

### Ficha
Los presets son bloques blancos de 40 px con el número en una celda oscura en VT323. Un preset ya hecho lleva la celda en teal, y el siguiente se marca con la etiqueta de contorno «siguiente». El segmentado son dos bloques y el elegido va en negro. Los campos son blancos con filete de tinta de 1 px. «Enviar compra» es un bloque negro de 52 px con el importe en cifras tabulares, y la respuesta de la API, un bloque blanco con su placa de estado.

### La lámina (signature)
SVG de 1000 × 640, decorativo (`aria-hidden`). Su alternativa en texto es la escalera de pasos, numerada con los mismos números de referencia.
- **Figura:** se dibuja dos veces, una en línea clara recortada a la mitad oscura y otra en tinta recortada a la salvia. Lleva los números 10–16 (adaptadores de entrada), 20–30 (puertos de entrada), 40 (dominio), 50–64 (puertos de salida) y, como referencias grandes, 100 (anillo de adaptadores), 200 (anillo de puertos) y 300 (dominio).
- **Puerto encendido:** relleno teal con texto en tinta, su cable en teal (teal oscuro sobre salvia) y sus ms en JetBrains Mono 300. En las trazas de fondo solo se marca el contorno, y un error lleva relleno blanco con trazo de fallo.
- **Tarjeta perforada:** teal, de x 300 a 720 y desde y 170 hasta el borde inferior. Tiene 19 columnas, una por pieza, con el número de referencia impreso en la fila de números; las cifras 0–9 en VT323 a 24 px; las zonas 11 (error) y 12 (varias llamadas); y la leyenda impresa abajo. La línea impresa de arriba dice el último golpe con su latencia en ms y, al acabar la traza, el resumen («O-141 · 6 TRADES · 60 @ 100,12» o «RECHAZO 422 · FAT_FINGER»).

### Tablas
Libro, ledger y artículo comparten el estilo: borde de 1 px con `filete-t`, cabecera `cab-t` a 12 px en negrita con 10 px de relleno, y filas separadas por filetes. Los rótulos de lado del libro («VENTA · ASKS») van en VT323. En el libro, cada nivel tiene su barra de profundidad y el diferencial va entre dos filetes de tinta.

### Paneles oscuros
La integridad y el log son paneles #2A2A2A, como los gráficos del blog. En la integridad, el Δ va a 40 px y «Integridad verificada» en una placa teal. En el log, JetBrains Mono 300 a 12 px, con el tipo de evento en teal.

### Artículo «Cómo funciona»
Es una columna de hasta 820 px con un filete de 1 px a la izquierda: firma, H2 a 64 px, entradilla y una tabla comparativa («Lo que afirmamos» frente a «La prueba, ahora mismo»). Por debajo de 560 px de contenedor, cada fila se apila.

### Motion
- **Perforación:** cada agujero se abre de arriba abajo en 140 ms con `cubic-bezier(0.23, 1, 0.32, 1)`.
- **Cables y barras:** avanzan en dos golpes de 90 ms (`steps(2, end)`), como una perforadora.
- **Casación:** el nivel que casa destella en teal en dos pasos de 180 ms, igual que el asiento nuevo del ledger (720 ms).
- **Pulsación:** `scale(.97–.985)` en 160 ms.

Con movimiento reducido no hay escalas, ni perforaciones animadas, ni cables que crecen. Los cambios de color se mantienen.

## Do's and Don'ts

### Do:
- **Do** poner toda la página sobre salvia #ABBAB9.
- **Do** construir la navegación con bloques blancos sueltos de 36 px, con la acción en negro.
- **Do** etiquetar con VT323, en oscuro o con contorno.
- **Do** usar la tarjeta perforada como estado real de la traza: cada agujero es un `port.touched`.
- **Do** escribir el texto de acento en teal de texto (#004E47) y usar el teal puro solo como relleno.
- **Do** acompañar cada fallo con su motivo escrito.

### Don't:
- **Don't** volver al marfil, a la arcilla, a la retícula de 120 px ni a la serif itálica de «Cinta de cotizaciones».
- **Don't** usar el teal #0AA99B como texto o línea fina sobre salvia (1,5:1).
- **Don't** poner sombras de elevación ni redondear esquinas.
- **Don't** usar VT323 en párrafos ni en cifras de tabla.
- **Don't** convertir la tarjeta en un adorno: si una columna está perforada es porque la traza tocó esa pieza.
