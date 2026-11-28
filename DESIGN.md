---
name: BookAF
description: Motor de órdenes en vivo donde cada orden baja por el corro de la arquitectura hexagonal y deja sellada su hora.
colors:
  suelo: "#EDEBE6"
  panel: "#F7F6F2"
  papel: "#FFFFFF"
  tinta: "#16181D"
  tinta-2: "#2A2D34"
  amarillo: "#F2C230"
  amarillo-claro: "#F8E3A1"
  amarillo-texto: "#6E5600"
  linea: "#D3CFC6"
  linea-fuerte: "#B4AFA4"
  suave: "#55575F"
  debil: "#6A6C73"
  sobre-oscuro: "#EDEBE6"
  sobre-oscuro-2: "#B9BAC0"
  fallo: "#B3261E"
  fallo-sobre-oscuro: "#FFB4AB"
  senal-viva: "#4FBF7F"
  corro-anillo-exterior: "#E2DED5"
  corro-anillo-medio: "#D6D1C6"
  j-demo1: "#1F4FBF"
  j-demo2: "#2A7F8F"
  j-demo3: "#8A6A2F"
  j-mm1: "#2E8B57"
  j-mm2: "#8C2F39"
  j-chaos: "#C8372D"
  j-house: "#16181D"
  j-system: "#8B8D94"
  j-mixto: "#A9A59C"
typography:
  display:
    fontFamily: "Red Hat Mono, ui-monospace, monospace"
    fontSize: "28px"
    fontWeight: 600
    lineHeight: 1
    letterSpacing: "-0.01em"
    fontFeature: "tnum"
  brand:
    fontFamily: "Barlow Condensed, Arial Narrow, sans-serif"
    fontSize: "24px"
    fontWeight: 700
    lineHeight: 1
    letterSpacing: "0.02em"
  headline:
    fontFamily: "Barlow Condensed, Arial Narrow, sans-serif"
    fontSize: "15px"
    fontWeight: 700
    lineHeight: 1
    letterSpacing: "0.08em"
  title:
    fontFamily: "Barlow Condensed, Arial Narrow, sans-serif"
    fontSize: "12px"
    fontWeight: 700
    lineHeight: 1
    letterSpacing: "0.1em"
  body:
    fontFamily: "Public Sans, system-ui, sans-serif"
    fontSize: "13px"
    fontWeight: 400
    lineHeight: 1.4
    fontFeature: "tnum"
  label:
    fontFamily: "Public Sans, system-ui, sans-serif"
    fontSize: "11px"
    fontWeight: 600
    lineHeight: 1.4
  number:
    fontFamily: "Red Hat Mono, ui-monospace, monospace"
    fontSize: "13px"
    fontWeight: 500
    lineHeight: 1.4
    fontFeature: "tnum"
  plate:
    fontFamily: "Barlow Condensed, Arial Narrow, sans-serif"
    fontSize: "11px"
    fontWeight: 600
    lineHeight: 1
    letterSpacing: "0.1em"
rounded:
  jk: "1px"
  r: "2px"
  dot: "50%"
spacing:
  xs: "4px"
  sm: "6px"
  md: "10px"
  block: "12px"
  gutter: "16px"
  hd-h: "40px"
  top-h: "52px"
components:
  button-send:
    backgroundColor: "{colors.amarillo}"
    textColor: "{colors.tinta}"
    typography: "{typography.headline}"
    rounded: "{rounded.r}"
    padding: "4px 10px"
    height: "40px"
  button-preset:
    backgroundColor: "{colors.papel}"
    textColor: "{colors.tinta}"
    typography: "{typography.body}"
    rounded: "{rounded.r}"
    padding: "0 10px"
    height: "32px"
  button-ghost:
    backgroundColor: "{colors.papel}"
    textColor: "{colors.tinta}"
    typography: "{typography.label}"
    rounded: "{rounded.r}"
    padding: "0 10px"
    height: "32px"
  button-ghost-hover:
    backgroundColor: "{colors.suelo}"
  button-chaos:
    backgroundColor: "{colors.papel}"
    textColor: "{colors.tinta}"
    rounded: "{rounded.r}"
    padding: "4px 8px"
    height: "36px"
  button-chaos-crash:
    backgroundColor: "{colors.tinta}"
    textColor: "{colors.papel}"
    rounded: "{rounded.r}"
    padding: "4px 8px"
    height: "36px"
  button-chaos-armed:
    backgroundColor: "{colors.amarillo}"
    textColor: "{colors.tinta}"
  input:
    backgroundColor: "{colors.papel}"
    textColor: "{colors.tinta}"
    typography: "{typography.number}"
    rounded: "{rounded.r}"
    padding: "0 9px"
    height: "32px"
  segmented-on:
    backgroundColor: "{colors.tinta}"
    textColor: "{colors.papel}"
    height: "32px"
  stamp:
    backgroundColor: "{colors.papel}"
    textColor: "{colors.tinta}"
    padding: "6px 8px"
  stamp-on:
    backgroundColor: "{colors.amarillo}"
    textColor: "{colors.tinta}"
  stamp-sim:
    backgroundColor: "{colors.amarillo-claro}"
  status-plate:
    backgroundColor: "{colors.tinta}"
    textColor: "{colors.papel}"
    typography: "{typography.plate}"
    padding: "4px 6px 3px"
  halt-plate:
    backgroundColor: "{colors.amarillo}"
    textColor: "{colors.tinta}"
    typography: "{typography.plate}"
    padding: "5px 8px 4px"
  topbar:
    backgroundColor: "{colors.tinta}"
    textColor: "{colors.sobre-oscuro}"
    height: "52px"
  spread-bar:
    backgroundColor: "{colors.tinta}"
    textColor: "{colors.papel}"
    typography: "{typography.number}"
    padding: "6px 16px"
  jacket:
    backgroundColor: "{colors.j-demo1}"
    rounded: "{rounded.jk}"
    width: "10px"
    height: "14px"
---

# Design System: BookAF

## Overview

**Creative North Star: "Parqué de corros"**

BookAF es un parqué de bolsa de los de antes, visto con luz de día: suelo claro de gris cálido, tinta casi negra y un solo color de sistema, el amarillo del personal de bolsa. Cada orden entra en el corro y baja escalón a escalón (entrada, puerto, dominio, puerto de salida, adaptador), y cada escalón se enciende en amarillo y deja estampada su hora y sus milisegundos. La pantalla demuestra la arquitectura en lugar de explicarla.

Es una interfaz de operación densa: cuerpo de 13 px, filas de libro de 22 px, controles de 32 px en escritorio, tres columnas y una franja inferior que caben en una sola pantalla a partir de 1200 × 760. Las superficies son planas y se separan con filetes finos; no hay tarjetas flotantes ni sombras blandas. Las cuentas se reconocen por su chaqueta, una placa de color plano, y las siglas van en versalita condensada como las placas del parqué.

El mundo rechaza dos cosas, confirmadas en el contrato de dirección: el terminal oscuro de exchange con verde neón y el dashboard SaaS de tarjetas.

**Key Characteristics:**
- Suelo claro de gris cálido y tinta casi negra; la barra superior, el spread y el dominio son las únicas masas oscuras.
- Amarillo como único color de sistema: traza, foco, estado del motor, siguiente paso y destello de casación.
- Chaqueta de color plano por cuenta, siempre acompañada del nombre de la cuenta.
- Tres voces tipográficas: placa condensada en mayúsculas, sans de interfaz y mono tabular para cada cifra.
- Filetes de 1 px, esquinas de 2 px y cero sombras de profundidad.
- Movimiento firma: el descenso por el corro, escalonado por traza.

## Colors

Paleta de parqué: neutros cálidos de papel y tinta, un amarillo de señal y una gama de chaquetas planas que solo identifican cuentas.

### Primary
- **Amarillo de parqué** (amarillo): el color del sistema. Escalón encendido del corro, sellos con hora, cable de traza, halo de foco, placa HALTED, botón «Enviar», preset siguiente, subrayado de la pestaña activa y destello del nivel que casa. Nunca se usa como decoración.
- **Amarillo pálido** (amarillo-claro): la misma señal rebajada para trazas de fondo (simulador y consultas), filas nuevas del ledger, líneas del usuario en el log, preset en curso y avisos de dato antiguo.
- **Amarillo de texto** (amarillo-texto): el amarillo oscurecido para texto sobre claro (AA): «siguiente», claves de prueba en «Cómo funciona», confirmación de copiado.

### Neutral
- **Suelo de parqué** (suelo): fondo de la página y del escenario del corro; también fondo del hover en botones fantasma y del código en línea.
- **Panel** (panel): fondo de las columnas de ficha, libro y franja inferior.
- **Papel** (papel): fondo de controles, sellos, nodos del corro y fichas de prueba.
- **Tinta** (tinta): texto principal, bordes de control, barra superior, barra del spread, dominio del corro y segmento activo.
- **Tinta segunda** (tinta-2): texto de párrafo largo y horas de los sellos.
- **Filete** (linea): todas las divisiones entre bloques, cabeceras y filas.
- **Filete fuerte** (linea-fuerte): bordes de botones secundarios pequeños, campos de solo lectura discontinuos y barra de desplazamiento.
- **Suave** (suave): texto secundario y cabeceras de tabla sobre panel (6,6:1).
- **Débil** (debil): metadatos, niveles vacíos, sellos apagados y libro detenido (5:1).
- **Sobre oscuro** (sobre-oscuro, sobre-oscuro-2): texto primario y secundario sobre la barra superior y el dominio.

### Tertiary: señales de estado
- **Fallo** (fallo): error de campo, rechazo en sellos, nodos y escalera, y fallo de integridad. Siempre con texto o código (FAT_FINGER, MARKET_HALTED), nunca solo color.
- **Fallo sobre oscuro** (fallo-sobre-oscuro): el motivo del rechazo dentro del dominio oscuro del corro.
- **Señal viva** (senal-viva): solo el punto de conexión «En directo», market makers activos y fase OPEN, sobre la barra oscura y siempre con su etiqueta al lado.

### Chaquetas por cuenta
- **DEMO-1** azul real (j-demo1), **DEMO-2** petróleo (j-demo2), **DEMO-3** ocre (j-demo3), **MM-1** verde (j-mm1), **MM-2** granate (j-mm2), **CHAOS-1** rojo (j-chaos), **HOUSE** tinta (j-house), **SYSTEM** gris (j-system).
- **Mixto** (j-mixto): nivel con varias cuentas, en rayado diagonal de 135° (3 px de color, 2 px de hueco). Una cuenta desconocida es una placa vacía con contorno de filete fuerte.

### Named Rules
**The One Signal Rule.** El amarillo significa «el sistema está actuando aquí ahora». Si un elemento amarillo no es traza, foco, estado del motor o el siguiente paso, sobra.

**The Jacket Rule.** El color de chaqueta solo identifica una cuenta, siempre en placa plana de 10 × 14 px (14 × 22 px en la cartera) y siempre con el nombre de la cuenta al lado. Las chaquetas no tiñen texto, fondos ni barras.

**The No Neon Rule.** Bids y asks no se colorean en verde y rojo: se distinguen por posición (asks arriba, bids abajo), por la etiqueta de grupo y por la opacidad de la barra de profundidad. El verde solo aparece como punto de estado o chaqueta.

## Typography

**Display Font:** Barlow Condensed (con Arial Narrow), pesos 500, 600 y 700, autoalojada.
**Body Font:** Public Sans (con system-ui), variable 400–700, autoalojada.
**Label/Mono Font:** Red Hat Mono (con ui-monospace), variable 400–600, autoalojada.

**Character:** La condensada en mayúsculas espaciadas hace de placa de parqué: rótulos, siglas y estados. Public Sans lleva la interfaz con neutralidad de formulario oficial, y Red Hat Mono pone cada cifra en columna, como en un reloj fechador.

### Hierarchy
- **Display** (Red Hat Mono 600, 28 px, 1; 24 px en escritorio bajo): el último precio. Es la cifra más grande de la pantalla, y lo es a propósito.
- **Brand** (Barlow Condensed 700, 24 px, 1, 0,02em): solo la marca «BookAF», con «AF» en amarillo.
- **Headline** (Barlow Condensed 700, 15 px, 1, 0,08em, mayúsculas): cabeceras de sección (Ficha de orden, Libro, El corro) y el botón «Enviar».
- **Title** (Barlow Condensed 700, 12 px, 1, 0,1em, mayúsculas): cabeceras de bloque y de grupo dentro de una sección; los títulos de «Cómo funciona» suben a 14 px.
- **Body** (Public Sans 400, 13 px, 1,4, tabular-nums): toda la interfaz. Los párrafos largos van a 65–75ch.
- **Label** (Public Sans 600, 11 px): etiquetas de campo y de cartera.
- **Number** (Red Hat Mono 500, 12–13 px): precios, cantidades, ms, horas, claves e identificadores.
- **Plate** (Barlow Condensed 600–700, 10,5–12 px, 0,08–0,12em, mayúsculas): placas de estado (HTTP 201, HALTED, INTEGRIDAD VERIFICADA), sellos, cabeceras de tabla y nodos del corro.

### Named Rules
**The Every Figure In Mono Rule.** Toda cifra que pueda cambiar o compararse va en Red Hat Mono con tabular-nums. El cuerpo también activa tabular-nums para que ninguna columna baile.

**The Plate Rule.** La condensada solo se usa en mayúsculas con tracking de 0,06–0,12em, como placa. Nunca en minúsculas ni para párrafos.

## Layout

Rejilla de operación sin márgenes exteriores: las secciones tocan los bordes y se separan con filetes de 1 px. El margen lateral interior es de 16 px en toda sección; los bloques llevan 12 × 16 px, las cabeceras de sección miden 40 px y la barra superior 52 px.

- **Escritorio ancho (≥ 1200 × 760):** una sola pantalla sin scroll de página. Tres columnas: ficha de 330 px a toda altura, libro de 380–420 px y el corro con el resto. Debajo del libro y el corro, una franja de pestañas de 220–260 px (28dvh). Entre 760 y 880 px de alto, las filas del libro bajan a 18 px.
- **Escritorio estrecho y tableta (900–1199 px):** ficha y libro lado a lado; el corro (mín. 420 px) y la franja inferior debajo, a ancho completo. Entre 900 y 1399 px la barra superior pasa a dos filas.
- **Móvil (< 900 px):** una columna por orden de tarea: ficha, caos, libro, corro y auditoría. Tickers con scroll horizontal a sangre, objetivos táctiles de 44 px, sellos en dos columnas y la columna de concepto del ledger oculta.
- **El corro por contenedor:** con 520 px o más de ancho dibuja el SVG de anillos; por debajo enseña la escalera de pasos, que siempre existe para lectores de pantalla.

Ritmo interno: huecos de 4, 6 y 10 px dentro de los bloques; 14 px entre grupos de la barra superior.

## Elevation & Depth

El sistema es plano. La profundidad no se hace con sombras: sale del tono (suelo, panel y papel), de los filetes y de los anillos concéntricos del corro, que bajan de tono hacia el centro hasta llegar al dominio en tinta. Las únicas `box-shadow` del código son anillos interiores o halos de estado, nunca sombras proyectadas.

### Shadow Vocabulary
- **Halo de foco** (`outline: 2px solid tinta; outline-offset: 2px; box-shadow: 0 0 0 5px amarillo`): el único halo de la interfaz, en cualquier elemento enfocado con teclado. En la barra oscura el contorno es amarillo y sin halo.
- **Contorno interior** (`box-shadow: inset 0 0 0 1.5px fallo` o `inset 0 0 0 2px amarillo`): placa de error de la API y punto de estado vacío. Es un trazo, no una elevación.

### Named Rules
**The Flat Floor Rule.** Ninguna superficie flota. Si algo tiene que destacar, cambia de tono (papel sobre panel, amarillo, tinta), no de altura.

## Shapes

Esquinas casi rectas: 2 px en todo control (botones, campos, segmentado, pastilla del ledger), 1 px en las chaquetas y en los nodos del corro, y 0 en sellos, placas y paneles. El único círculo es el punto de estado de 8 px. La silueta firma es el octógono de chaflán: los tres anillos del corro, el anillo interior del dominio y el favicon. El rayado diagonal de 135° es la cinta de aviso del parqué y marca solo el peligro (Flash Crash, placa HALTED) o la mezcla de cuentas (chaqueta mixta). Los bordes discontinuos significan «inactivo o de solo lectura»: campo desactivado, validez calculada, sello apagado, nodo en reposo y nivel vacío.

## Components

### Botones
Táctiles y rectos: se hunden un poco al pulsar y no se elevan nunca.
- **Shape:** esquinas de 2 px, alto de 32 px (40 px el principal y 36 px los de caos; 44 px en móvil).
- **Enviar (principal):** amarillo con texto en tinta, en placa condensada de 15 px. El importe estimado va al lado en mono, separado por «·». Hover: `brightness(.96)`. Ocupado: `saturate(.4)` y cursor de progreso.
- **Preset:** fila de papel con borde de 1 px, número en mono y texto. El siguiente del recorrido lleva un contorno interior amarillo de 2 px y la placa «siguiente»; el que está en curso, fondo amarillo pálido. Hover: el borde pasa a tinta.
- **Fantasma («Nueva clave», «Pausar»):** papel con borde de tinta; en hover, fondo suelo.
- **Caos:** papel con borde de tinta. Flash Crash va en tinta con cinta de aviso amarilla al 24 %; el control armado (pausa activa) pasa a amarillo.
- **Pulsación:** `scale(.97–.98)` en 160 ms con ease-out. Desaparece con movimiento reducido.

### Segmentado (Compra / Venta)
Dos mitades dentro de un marco de tinta de 1 px. La opción activa va en tinta con texto blanco y la otra en papel. El foco dibuja el halo sobre la mitad enfocada.

### Campos
- **Style:** papel, borde cálido de 1 px, esquinas de 2 px y texto en mono de 13 px (los select en sans).
- **Focus:** el halo de foco global.
- **Error / Disabled:** el error dobla el borde en rojo de fallo con mensaje de 11,5 px debajo; el campo desactivado o calculado es transparente con borde discontinuo y texto suave.

### Barra superior
Tinta a todo el ancho y 52 px de alto. Los tickers son botones con `aria-pressed`: el activo va en blanco con una regla amarilla de 3 px en la base. Los estados llevan punto y texto (verde vivo, amarillo reconectando, aro amarillo caído); la fase HALTED se vuelve placa amarilla con cuenta atrás. La pastilla del ledger lleva borde gris de 1 px y una marca SVG amarilla, y en fallo se invierte a amarillo. «Datos simulados» va siempre en un recuadro discontinuo.

### Libro de órdenes
Tabla fija con asks arriba y bids abajo y la barra del spread en tinta entre ambos, con las cifras en amarillo. La profundidad se mide en escala fija (barra llena = 100 títulos): una barra de tinta al 9 % en asks y al 17 % en bids, con un tope de tinta de 3 px cuando el nivel desborda la escala. Los niveles vacíos son filas discontinuas con «sin nivel». El mejor nivel va en seminegrita. La columna de cuenta muestra las chaquetas y sus nombres. Con el mercado detenido, el libro pasa a texto débil y aparece una nota con el motivo y la cuenta atrás.

### Placas de estado
Placa condensada sin radio. Respuesta normal: tinta con texto blanco; creada o aceptada: tinta con texto amarillo; repetición idempotente: amarillo; error: papel con contorno rojo y código. HALTED: amarillo con cinta de aviso al 12 %. Integridad: tinta con texto amarillo; en fallo, rojo de fallo con texto blanco.

### Pestañas
Texto en sans de 13 px y 38 px de alto. La pestaña activa pasa a tinta con regla amarilla de 3 px, igual que los tickers.

### El corro (componente firma)
SVG de 760 × 470 con tres octógonos concéntricos. El anillo exterior (corro-anillo-exterior) lleva los adaptadores driving y driven, el medio (corro-anillo-medio) los puertos IN y OUT, y el centro es el dominio en tinta, con su nombre en amarillo y sus ms en mono. Los nodos son chips de papel de 26 px con borde de tinta; en reposo, fondo cálido con borde gris discontinuo.

Al llegar una traza, los nodos se encienden en orden: entrada, puerto IN, dominio y cada puerto OUT con su adaptador. Cada nodo encendido pasa a amarillo con borde de 1,5 px y estampa sus ms. Un cable amarillo de 4 px se dibuja desde el escalón anterior, y el dominio enciende un aro amarillo interior. Si hay rechazo, el nodo afectado lleva borde de fallo de 2 px, el aro del dominio pasa a discontinuo rojo y el código del motivo aparece bajo los ms. Las trazas de fondo usan amarillo pálido y un cable de 2,5 px.

Debajo van cinco **sellos** (1 · Entrada … 5 · Driven) con borde de tinta de 1,5 px, placa, hora hh:mm:ss.mmm y ms. Se encienden en amarillo, en pálido si son de simulador, en rojo de fallo si hay error y con borde discontinuo cuando están apagados. Por debajo de 520 px de contenedor, la **escalera** sustituye al SVG: una lista numerada de peldaños que se encienden en amarillo con la misma lógica.

**Movimiento del corro:** el hueco entre golpes es de 1100 ms dividido entre el número de golpes, entre 45 y 150 ms, de modo que el descenso dura como mucho unos 1,5 s. El adaptador se enciende como mucho 70 ms después de su puerto. El cable crece con `stroke-dashoffset` en 160 ms con ease-out, y los ms aparecen con un fundido de 140 ms. Si una traza tiene más de 24 llamadas de salida, se agrupan en un golpe por puerto con el total.

### Ledger y log
El ledger es una tabla con cabecera fija y bloques por asiento (cabecera con secuencia, hora y hash en mono), una chaqueta por cuenta y débito y crédito en mono alineados a la derecha. Las filas nuevas entran con un fundido desde amarillo pálido de 1,2 s. A su lado, el panel de integridad suma ΣD y ΣC, separa el total Δ con una regla de tinta de 2 px y cierra con la placa de verificación. El log va en mono de 12 px con interlineado de 1,7, y las líneas del usuario se resaltan en amarillo pálido.

### Movimiento y movimiento reducido
- **Curva única:** `cubic-bezier(0.23, 1, 0.32, 1)` (ease-out) para todo lo que se mueve; los cambios de color usan `ease` de 120 a 150 ms.
- **Destello de casación:** el nivel que casa y el último precio pasan de amarillo al 95 % a transparente en 650 ms, como mucho una vez por fila cada 350 ms.
- **Barra de profundidad:** `scaleX` en 180 ms.
- **Movimiento reducido:** sin escala al pulsar y sin barras ni cables que crecen. El corro aplica todos los golpes a la vez y el destello se acorta a 450 ms. Los cambios de color se mantienen porque son la información.

## Do's and Don'ts

### Do:
- **Do** reservar el amarillo (amarillo) para traza, foco, estado del motor, siguiente paso y casación (The One Signal Rule).
- **Do** acompañar cada chaqueta del nombre de su cuenta, y cada color de estado de un texto, código o signo.
- **Do** poner toda cifra en Red Hat Mono con tabular-nums y toda hora en formato de sello hh:mm:ss.mmm.
- **Do** separar las superficies con filetes de 1 px (linea) y tonos (suelo, panel, papel), con esquinas de 2 px.
- **Do** usar borde discontinuo para lo inactivo o de solo lectura, y cinta diagonal de 135° solo para el peligro o la mezcla de cuentas.
- **Do** usar el mismo halo de foco (tinta de 2 px y amarillo de 5 px) en todos los elementos interactivos.
- **Do** escalonar el movimiento por traza con ease-out, y que con movimiento reducido se quede el color y se vaya el desplazamiento.

### Don't:
- **Don't** pintar bids y asks de verde y rojo, ni usar fondos oscuros con verde neón de terminal de exchange.
- **Don't** montar tarjetas con sombra o radio grande al estilo dashboard SaaS: ninguna superficie lleva sombra proyectada ni más de 2 px de radio.
- **Don't** teñir texto, barras o fondos con el color de una chaqueta.
- **Don't** usar la condensada en minúsculas ni en párrafos.
- **Don't** mostrar cifras que no salgan de una medición real del sistema; los datos simulados van marcados como tales.
