---
name: BookAF
description: Motor de órdenes en vivo donde la traza de cada orden se imprime en una cinta continua y cada tramo mide su latencia real.
colors:
  suelo: "#F5F4EE"
  papel: "#FFFFFF"
  tinta: "#141413"
  tinta-2: "#2B2B29"
  salvia: "#ABBAB9"
  arcilla: "#D97757"
  arcilla-texto: "#A9512F"
  arcilla-velo: "#F0D3C6"
  linea: "#DEDCD3"
  linea-campo: "#8A8880"
  suave: "#6B6A64"
  sobre-tinta: "#F5F4EE"
  sobre-tinta-2: "#B9B7AE"
  fallo: "#A8321E"
  fallo-claro: "#F2B8A4"
  j-demo1: "#141413"
  j-demo2: "#5A6463"
  j-demo3: "#8B7F66"
  j-mm1: "#ABBAB9"
  j-mm2: "#7D8C8B"
  j-chaos: "#6E3B2E"
  j-house: "#3F4A49"
  j-system: "#B9B7AE"
  j-mixto: "#DEDCD3"
typography:
  display:
    fontFamily: "Schibsted Grotesk, system-ui, sans-serif"
    fontSize: "120px"
    fontWeight: 500
    lineHeight: 0.92
    letterSpacing: "-0.04em"
    fontFeature: "\"tnum\" 1"
  headline:
    fontFamily: "Schibsted Grotesk, system-ui, sans-serif"
    fontSize: "22px"
    fontWeight: 500
    lineHeight: 1.2
    letterSpacing: "-0.02em"
  title:
    fontFamily: "Schibsted Grotesk, system-ui, sans-serif"
    fontSize: "17px"
    fontWeight: 600
    lineHeight: 1.25
    letterSpacing: "-0.01em"
  brand:
    fontFamily: "Schibsted Grotesk, system-ui, sans-serif"
    fontSize: "19px"
    fontWeight: 600
    lineHeight: 1
    letterSpacing: "-0.02em"
  body:
    fontFamily: "Schibsted Grotesk, system-ui, sans-serif"
    fontSize: "14px"
    fontWeight: 400
    lineHeight: 1.45
    fontFeature: "\"tnum\" 1"
  numeric:
    fontFamily: "JetBrains Mono, ui-monospace, monospace"
    fontSize: "13.5px"
    fontWeight: 400
    lineHeight: 1.45
    fontFeature: "\"tnum\" 1"
  label:
    fontFamily: "JetBrains Mono, ui-monospace, monospace"
    fontSize: "11px"
    fontWeight: 500
    lineHeight: 1.2
    letterSpacing: "0.08em"
  caption:
    fontFamily: "Source Serif 4, Georgia, serif"
    fontSize: "15px"
    fontWeight: 400
    lineHeight: 1.5
rounded:
  none: "0px"
  dot: "50%"
spacing:
  hair: "2px"
  xs: "4px"
  sm: "8px"
  md: "12px"
  lg: "18px"
  pad: "28px"
  pad-movil: "18px"
  col: "120px"
  barra: "56px"
  cinta: "56px"
  cinta-movil: "44px"
  control: "36px"
  tactil: "44px"
components:
  button-primary:
    backgroundColor: "{colors.tinta}"
    textColor: "{colors.sobre-tinta}"
    typography: "{typography.body}"
    rounded: "{rounded.none}"
    padding: "4px 12px"
    height: "48px"
  button-primary-hover:
    backgroundColor: "{colors.tinta-2}"
    textColor: "{colors.sobre-tinta}"
  button-ghost:
    backgroundColor: "transparent"
    textColor: "{colors.tinta}"
    rounded: "{rounded.none}"
    padding: "0 12px"
    height: "36px"
  button-ghost-hover:
    backgroundColor: "{colors.papel}"
  button-chaos-armed:
    backgroundColor: "{colors.papel}"
    textColor: "{colors.fallo}"
    rounded: "{rounded.none}"
    padding: "4px 10px"
    height: "42px"
  input:
    backgroundColor: "{colors.papel}"
    textColor: "{colors.tinta}"
    typography: "{typography.numeric}"
    rounded: "{rounded.none}"
    padding: "0 10px"
    height: "36px"
  segmented-checked:
    backgroundColor: "{colors.tinta}"
    textColor: "{colors.sobre-tinta}"
    rounded: "{rounded.none}"
    height: "36px"
  tape:
    backgroundColor: "{colors.salvia}"
    textColor: "{colors.tinta}"
    height: "{spacing.cinta}"
  tape-segment:
    backgroundColor: "{colors.papel}"
    textColor: "{colors.tinta}"
    rounded: "{rounded.none}"
    padding: "0 6px"
    height: "40px"
  tape-segment-hot:
    backgroundColor: "{colors.arcilla}"
    textColor: "{colors.tinta}"
  tape-segment-sum:
    backgroundColor: "{colors.tinta}"
    textColor: "{colors.sobre-tinta}"
    padding: "0 10px"
  label-block:
    backgroundColor: "{colors.papel}"
    textColor: "{colors.tinta}"
    rounded: "{rounded.none}"
    padding: "5px 9px"
  label-block-hover:
    backgroundColor: "{colors.tinta}"
    textColor: "{colors.sobre-tinta}"
  status-plate:
    backgroundColor: "{colors.tinta}"
    textColor: "{colors.sobre-tinta}"
    typography: "{typography.label}"
    padding: "4px 6px"
  tab-active:
    textColor: "{colors.tinta}"
    typography: "{typography.body}"
    height: "44px"
---

# Design System: BookAF

## Overview

**Creative North Star: "La cinta de cotizaciones"**

BookAF es una hoja de papel marfil impresa con tinta casi negra, atravesada por una cinta de teletipo en salvia donde cada orden deja su traza. La cinta es el instrumento central: cada puerto que toca la orden imprime un tramo blanco cuya anchura es su latencia, en una escala logarítmica fija y declarada en la propia cinta (anchura = 22 · log₂(1 + ms / 0,01) px en escritorio, 14 en móvil; regla con marcas en 0,01 · 0,1 · 1 · 10 ms). Lo que se mide es lo que se pinta.

Todo lo demás es tipografía, filetes de 1 px y una retícula de columnas de 120 px que se ve en el fondo. No hay sombras, no hay radios, no hay tarjetas flotando: la profundidad del libro son barras de 2 px y la arquitectura hexagonal es un dibujo a línea. Una sola señal de color, la arcilla, marca lo que está pasando ahora: el tramo activo, el puerto encendido, el foco y la casación. La densidad es de terminal de operador, pero con la calma de un espécimen tipográfico.

El mundo rechaza el terminal oscuro de exchange, el dashboard SaaS de tarjetas y el parqué amarillo anterior («Parqué de corros»), descartado por parecerse a PayAF.

**Key Characteristics:**
- Suelo marfil y tinta casi negra; salvia solo como fondo de la cinta y de las etiquetas.
- Arcilla como única señal, siempre de relleno o trazo, nunca como texto sobre claro.
- Cinta logarítmica con regla visible: la anchura de cada tramo es su duración.
- Retícula de columnas visible en filetes de 1 px cada 120 px.
- Radio 0, sin sombras de elevación, barras de profundidad de 2 px.
- Grotesca para interfaz y precio, mono para toda cifra y sello, serif itálica solo en los pies.
- Movimiento en dos saltos de 90 ms, sin interpolación.

## Colors

Una paleta de papel y tinta con una sola nota caliente: marfil, blanco, casi negro, un gris verdoso de fondo para la cinta y la arcilla como señal.

### Primary
- **Arcilla** (`arcilla`): la señal. Rellena el tramo activo de la cinta, el puerto encendido del hexágono, el cable que se dibuja hasta él y el anillo del dominio. Sobre ella el texto va siempre en tinta (5,9:1). Sobre el suelo solo alcanza 2,8:1, así que nunca se usa como texto ni como única marca de un estado.
- **Arcilla oscurecida** (`arcilla-texto`): la misma señal cuando tiene que leerse. Anillo de foco de 2 px y cursor de los campos (4,9:1 sobre suelo, 5,4:1 sobre papel).
- **Arcilla rebajada** (`arcilla-velo`): la señal en voz baja. Selección de texto, trazas de fondo en la escalera y el destello de un asiento nuevo del ledger.

### Secondary
- **Salvia** (`salvia`): el fondo de la cinta y de la placa de repetición idempotente. Es suelo, no señal: nunca marca un estado activo. Sobre ella solo va tinta (9,2:1).

### Neutral
- **Suelo marfil** (`suelo`): el fondo de toda la página y de las cabeceras pegajosas.
- **Papel** (`papel`): los bloques blancos: tramos de la cinta, etiquetas («Datos simulados», ΣD − ΣC), campos, pruebas y notas. Es la única superficie elevada, y se eleva por color, no por sombra.
- **Tinta** (`tinta`): texto principal (16,7:1 sobre suelo), filetes fuertes, la acción primaria, la opción marcada, el tramo de resumen y las barras de compra del libro.
- **Tinta segunda** (`tinta-2`): hover y estado ocupado de los botones en tinta; texto de detalle y de párrafos largos.
- **Texto suave** (`suave`): secundario, etiquetas de campo y cabeceras de sección (4,9:1 sobre suelo, 5,4:1 sobre papel).
- **Filete** (`linea`): la retícula: divisiones entre columnas y filas, bordes de las cajas de prueba.
- **Filete de campo** (`linea-campo`): borde de campos y controles (3,2:1 sobre suelo, el mínimo para un límite de control).
- **Sobre tinta** (`sobre-tinta`, `sobre-tinta-2`): texto principal (16,7:1) y secundario (9,2:1) dentro de bloques en tinta.

### Estado
- **Fallo** (`fallo`): rechazos, errores de campo, desconexión y mercado detenido (6,1:1 sobre suelo, 6,7:1 sobre papel). Siempre con texto al lado; en bloques de error va como texto y anillo interior de 1 px sobre papel.
- **Fallo claro** (`fallo-claro`): el fallo dentro del dominio en tinta del hexágono (10,7:1 sobre tinta).

### Cuentas
- **Puntos de cuenta** (`j-demo1` … `j-mixto`): un cuadrado de 6 px por cuenta en tonos apagados sacados de la propia paleta (tintas, salvias, un pardo). Siempre con el nombre de la cuenta al lado; la cuenta mixta o desconocida es un cuadrado vacío con filete de campo.

### Named Rules
**The Una Sola Señal Rule.** La arcilla es lo único que tiene color en la pantalla, y significa «esto está pasando ahora». Si algo no es la traza activa, el foco o la casación, no lleva arcilla.

**The Arcilla No Se Lee Rule.** La arcilla de relleno nunca es texto sobre claro (2,8:1). Cuando la señal tiene que leerse, se usa la arcilla oscurecida; cuando lleva texto encima, el texto es tinta.

**The Fallo Con Nombre Rule.** El rojo de fallo nunca va solo: siempre acompaña al motivo escrito.

## Typography

**Display Font:** Schibsted Grotesk (con system-ui, sans-serif)
**Body Font:** Schibsted Grotesk (con system-ui, sans-serif)
**Label/Mono Font:** JetBrains Mono (con ui-monospace, monospace)
**Caption Font:** Source Serif 4, solo itálica 400 (con Georgia, serif)

**Character:** Una grotesca de periódico, compacta y seria, lleva la interfaz y el precio enorme; una mono técnica lleva toda cifra, sello, ticker y cabecera; y una serif itálica habla en voz baja en los pies que explican qué se está viendo. Las tres se sirven autoalojadas en WOFF2 (latin y latin-ext). Las cifras son tabulares en toda la página.

### Hierarchy
- **Display** (500, hasta 120px, 0,92): el último precio en el libro. Se ajusta al ancho de la columna con una query de contenedor para no partirse nunca.
- **Headline** (500, 22px, 1,2): el total de integridad del ledger.
- **Brand** (600, 19px, 1): la marca en la barra superior.
- **Title** (600, 17px, 1,25): títulos de las afirmaciones de «Cómo funciona», con `text-wrap: balance`.
- **Body** (400, 14px, 1,45): interfaz, presets, pestañas, botones (500). Párrafos hasta 65ch.
- **Numeric** (400, 13,5px): precios del libro, campos, importes; 11 a 12,5px en sellos, log y ledger.
- **Label** (500, 11px, 0,08em, mayúsculas): cabeceras de sección (`h2`), cabeceras de tabla, placas de estado y de ticker.
- **Caption** (itálica 400, 15–16px, 1,5): pies del hexágono, estado vacío de la respuesta y entrada de «Cómo funciona», hasta 52–62ch.

### Named Rules
**The Toda Cifra Es Mono Rule.** Precio del libro aparte (grotesca a 120px), toda cifra, sello, ms, ticker e identificador va en JetBrains Mono con cifras tabulares.

**The Serif Solo Explica Rule.** Source Serif 4 itálica es la voz de los pies explicativos y de nada más: ni titulares, ni botones, ni datos.

## Layout

La página se apoya en una retícula de columnas visible: el fondo pinta un filete de 1 px casi imperceptible (tinta al 4,5 %) cada 120 px, y las divisiones reales caen sobre ella. Debajo de la barra superior de 56 px corre la cinta de 56 px a todo el ancho, con la regla de escala a la izquierda y los tramos entrando por la derecha y fundiéndose en la salvia por la izquierda (máscara de 56 px).

- **Escritorio (≥1200px):** tres columnas en el primer pliegue, ficha de 360px, libro de 480px y hexágono flexible, con una altura mínima de pantalla menos barra y cinta. Debajo, el caos en la primera columna y la auditoría (ledger, log, «Cómo funciona») ocupando las otras dos; el aside del ledger mide 360px para que su filete caiga sobre la retícula.
- **Tableta y escritorio estrecho (900–1199px):** ficha de 340px y libro lado a lado; el hexágono a todo el ancho (hasta 860px); caos y auditoría debajo. Entre 900 y 1359px la barra superior pasa a dos filas.
- **Móvil (<900px):** una columna por orden de tarea. El margen interior baja de 28 a 18px, la cinta a 44px con tramos de 34px, los tickers se desplazan en horizontal y todo control mide al menos 44px. El hexágono pasa a una versión mini y, por debajo de 440px de contenedor, a una escalera de pasos.

El ritmo interior usa 4, 8, 12 y 18px; las cabeceras de sección llevan 26px arriba y 14px abajo. Las secciones se separan solo por filetes de 1 px.

### Named Rules
**The Retícula A La Vista Rule.** Las divisiones caen sobre la retícula de 120px. Una columna nueva se mide en módulos o se alinea con un filete existente.

**The Escala Declarada Rule.** La cinta usa una sola escala logarítmica para todas las trazas, y la regla que la explica se dibuja con la misma fórmula que los tramos. No se cambia la escala por traza.

## Elevation & Depth

El sistema es plano. No hay sombras de elevación: la jerarquía de superficies se hace con color (suelo marfil, bloque blanco, bloque en tinta) y con filetes de 1 px. Los únicos `box-shadow` del build son anillos interiores de 1–1,5px que funcionan como borde (bloques de fallo, puntos de estado, tramos de fondo), nunca como sombra proyectada.

La profundidad del libro se dibuja con barras de 2px que crecen desde detrás del precio más largo: tinta en compras, tinta al 35 % en ventas, y una barra de 8px rematada por un tope vertical cuando un nivel pasa de 100 títulos.

### Named Rules
**The Plano Por Color Rule.** Una superficie sube de nivel cambiando a papel o a tinta, nunca con sombra. Un anillo interior de 1px es un borde, no una elevación.

## Shapes

Radio 0 en todo: botones, campos, tramos, etiquetas, cajas y el control segmentado. La única forma redonda es el punto de estado de 7px de la barra superior; los puntos de cuenta son cuadrados de 6px. El hexágono es un dibujo a línea de 1px en tinta (`vector-effect: non-scaling-stroke`), con bandas discontinuas 3·3 para las capas exteriores, nodos rectangulares sin relleno y el dominio como hexágono macizo en tinta. Los cables activos son trazos de arcilla de 2px que se dibujan con `stroke-dashoffset`.

## Components

### Buttons
Rectángulos secos de esquina viva que responden con un leve encogimiento.
- **Shape:** sin radio (0px).
- **Primary («Enviar orden»):** bloque en tinta con texto sobre tinta, 48px de alto, 500 a 15px, con el importe en mono a 13,5px detrás de un «·». Si el importe no cabe, baja a una segunda línea sin el separador.
- **Hover / Active:** hover a tinta segunda en 150ms; al pulsar `scale(.98)` en 160ms con `cubic-bezier(0.23, 1, 0.32, 1)`. Ocupado: tinta segunda y cursor de progreso.
- **Ghost:** filete de tinta de 1px, fondo transparente, 36px de alto; hover a papel; al pulsar `scale(.97)`.
- **Caos:** como el ghost a 42px; la variante en tinta rellena; armado, pasa a papel con texto y anillo de fallo.
- **Focus:** anillo de arcilla oscurecida de 2px separado 2px, el mismo en toda la página.

### Chips / Etiquetas
- **Bloque de etiqueta:** bloque de papel sin borde, 12,5px, 5·9px de relleno («Datos simulados», ΣD − ΣC). La etiqueta del ledger invierte a tinta al pasar por encima y a fallo cuando el ledger no cuadra.
- **Placa de estado:** mono 11px en mayúsculas sobre tinta; repetición idempotente sobre salvia; error como texto y anillo de fallo sobre papel.
- **Placa de detenido:** filete de tinta de 1px sobre papel, mono 11px.

### Cards / Containers
- **Corner Style:** sin radio.
- **Background:** papel sobre el suelo.
- **Shadow Strategy:** ninguna (ver Elevation & Depth).
- **Border:** filete de 1px (`linea`); las notas sobre el libro llevan filete de tinta.
- **Internal Padding:** 10·12px.

### Inputs / Fields
- **Style:** papel con filete de campo de 1px, 36px de alto, sin radio, valor en mono 13,5px; el placeholder en grotesca suave con elipsis.
- **Focus:** anillo de arcilla oscurecida de 2px.
- **Error / Disabled:** error con borde y anillo interior de fallo y el mensaje en fallo a 12px debajo; desactivado con borde discontinuo y fondo transparente.
- **Segmentado (Compra / Venta):** caja con filete de tinta y dos mitades; la marcada se rellena en tinta.

### Navigation
- **Tickers de la barra:** símbolo en mono suave y precio en mono 13px; el activo pasa a tinta con un subrayado de 1,5px.
- **Pestañas:** grotesca 500 a 14px en suave, 44px de alto; la activa en tinta con subrayado de 2px sobre el filete inferior.
- **Enlaces:** tinta, sin subrayado en la barra (subrayado de 1px al pasar), desplazado 3px.

### La cinta (signature)
Banda de salvia de 56px con filete inferior en tinta. A la izquierda, la regla: «escala log · ms» y una línea con marcas en 0,01 · 0,1 · 1 · 10 ms. Cada `port.touched` añade un tramo de papel de 40px de alto, con el sello en mono 11px suave y el puerto en grotesca 12,5px, separado 2px del anterior. El tramo activo va en arcilla; el de error, texto y anillo de fallo; los de trazas de fondo, sin relleno y con un anillo de tinta al 55 %. Cada traza se cierra con un tramo de resumen en tinta (hasta 440px). Si el texto no cabe, el tramo va desnudo.

### Libro
Tabla mono a 13,5px con filas de 25px, cabeceras en label suave, precio enorme encima y el diferencial entre dos filetes de tinta. Barras de profundidad de 2px (ver Elevation & Depth). Mercado detenido: cifras en suave y barras al 40 %.

### Hexágono a línea
Dibujo SVG a línea de los puertos de la arquitectura. Puertos sin tocar con filete claro y texto muy tenue; el encendido, relleno de arcilla con filete y texto en tinta, y su cable dibujándose en arcilla; en trazas de fondo, solo un filete de arcilla. Los ms de cada puerto aparecen en mono al encenderse. Su alternativa accesible es la escalera de pasos (cajas de papel con filete), que se muestra en contenedores estrechos.

### Motion
Los cambios de la traza avanzan en dos saltos de 90ms sin interpolación (`steps(2, end)`, 180ms): crecimiento de las barras del libro, cables del hexágono y empuje de la cinta. Un asiento nuevo del ledger destella en arcilla rebajada y se apaga en dos pasos (720ms). Con movimiento reducido no hay escalas al pulsar ni barras o cables que crecen; los cambios de color se mantienen.

## Do's and Don'ts

### Do:
- **Do** reservar la arcilla (#D97757) para la traza activa, el puerto encendido, la casación y el foco; nada más lleva color.
- **Do** poner texto en tinta sobre la arcilla y usar la arcilla oscurecida (#A9512F) cuando la señal tenga que leerse.
- **Do** escribir toda cifra, sello y ms en JetBrains Mono con cifras tabulares.
- **Do** separar las zonas con filetes de 1px que caigan sobre la retícula de 120px.
- **Do** elevar una superficie cambiándola a papel o a tinta, con radio 0.
- **Do** animar los cambios de la traza en dos saltos de 90ms (`steps(2, end)`) y quitar escalas y crecimientos con movimiento reducido.
- **Do** acompañar cada fallo con su motivo escrito.

### Don't:
- **Don't** usar sombras proyectadas ni de elevación; un anillo interior de 1px solo vale como borde.
- **Don't** redondear esquinas; la única forma redonda es el punto de estado de 7px.
- **Don't** usar la arcilla como texto sobre suelo o papel (2,8:1).
- **Don't** usar la salvia para marcar un estado activo; es el fondo de la cinta.
- **Don't** poner Source Serif 4 en titulares, botones o datos.
- **Don't** cambiar la escala de la cinta por traza ni dibujar la regla con otra fórmula que la de los tramos.
- **Don't** volver al terminal oscuro, al dashboard de tarjetas ni al amarillo del parqué anterior.
