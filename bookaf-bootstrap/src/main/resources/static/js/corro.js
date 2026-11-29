// La lámina: el hexágono de la arquitectura dibujado como figura de patente («FIG. 1») y, encima, la tarjeta
// perforada donde cada orden deja su traza (tarjeta.js). Cada petición baja escalón a escalón por el hexágono:
// ENTRADA (adaptador driving) → PUERTO IN (aplicación) → DOMINIO → PUERTOS OUT → ADAPTADORES DRIVEN.
//
// La lámina tiene la mitad izquierda oscura y la derecha salvia, así que la figura se dibuja dos veces: en línea
// clara recortada a la izquierda y en línea oscura recortada a la derecha. Cada pieza es un «gemelo» (Twin) y todo
// cambio de estado se aplica a las dos copias a la vez.
// Cada golpe que enciende un puerto se emite también como «trace:beat»: la tarjeta perfora la columna de ese puerto.
import { state, on, emit, h, setText } from './core.js';
import { ms, clock, parseIso, money, qty } from './format.js';
import { STATUS, REASONS } from './core.js';

const NS = 'http://www.w3.org/2000/svg';
const svg = document.getElementById('ring');
const stage = document.getElementById('corro-stage');
const ladder = document.getElementById('ladder');
const capEl = document.getElementById('corro-cap');
const sumEl = document.getElementById('corro-sum');
const idEl = document.querySelector('[data-corro-id]');
const simToggle = document.getElementById('sim-toggle');

const DRIVING = [['REST', 'REST'], ['WebSocket', 'WS'], ['CLI', 'CLI'], ['SIM', 'SIM']];
const IN_PORTS = ['SubmitOrderUseCase', 'CancelOrderUseCase', 'GetOrderBookUseCase', 'GetLedgerAuditUseCase', 'ManageChaosUseCase', 'MarketHousekeepingUseCase'];
const OUT_PORTS = ['OrderBookRepository', 'AccountRepository', 'LedgerRepository', 'TradeRepository', 'IdempotencyStore', 'TransactionRunner', 'EventPublisher', 'MarketDataFeed'];

/** Nombres cortos en español; el nombre Java real va en el <title> y en la escalera. */
const SHORT = {
  SubmitOrderUseCase: 'Enviar orden', CancelOrderUseCase: 'Cancelar orden', GetOrderBookUseCase: 'Consultar libro',
  GetLedgerAuditUseCase: 'Auditar ledger', ManageChaosUseCase: 'Caos', MarketHousekeepingUseCase: 'Mantenimiento',
  OrderBookRepository: 'Libro', AccountRepository: 'Cuentas', LedgerRepository: 'Ledger', TradeRepository: 'Trades',
  IdempotencyStore: 'Idempotencia', TransactionRunner: 'Transacción', EventPublisher: 'Eventos', MarketDataFeed: 'Feed',
  SequencePort: 'Secuencias', ClockPort: 'Reloj',
};
export const short = (port) => SHORT[port] || port.replace(/(UseCase|Repository|Port|Store)$/, '');

/** Familia del adaptador real: «Memoria», «JPA», «Simulador»… */
export function adapterFamily(adapter = '') {
  if (adapter.startsWith('InMemory')) return 'Memoria';
  if (adapter.startsWith('Jpa')) return 'JPA';
  if (adapter.startsWith('Jdbc')) return 'JDBC';
  if (adapter.startsWith('Outbox')) return 'Outbox';
  if (adapter === 'MarketMakerSimulator') return 'Simulador';
  return adapter.length > 10 ? `${adapter.slice(0, 9)}…` : adapter;
}

/** Números de referencia de la figura, como en una lámina de patente. Son también las columnas de la tarjeta. */
const NUM = {
  REST: 10, WebSocket: 12, CLI: 14, SIM: 16,
  SubmitOrderUseCase: 20, CancelOrderUseCase: 22, GetOrderBookUseCase: 24, GetLedgerAuditUseCase: 26, ManageChaosUseCase: 28, MarketHousekeepingUseCase: 30,
  DOMINIO: 40,
  OrderBookRepository: 50, AccountRepository: 52, LedgerRepository: 54, TradeRepository: 56, IdempotencyStore: 58, TransactionRunner: 60, EventPublisher: 62, MarketDataFeed: 64,
};

/** Columnas de la tarjeta perforada, en el orden de la figura: entrada, puertos in, dominio y puertos out. */
export const COLUMNS = [
  ...DRIVING.map(([k, l]) => ({ key: `drv:${k}`, num: NUM[k], label: l })),
  ...IN_PORTS.map((p) => ({ key: `in:${p}`, num: NUM[p], label: short(p) })),
  { key: 'dom', num: NUM.DOMINIO, label: 'Dominio' },
  ...OUT_PORTS.map((p) => ({ key: `out:${p}`, num: NUM[p], label: short(p) })),
];
const colOf = (key) => COLUMNS.findIndex((c) => c.key === key);

/* ── Geometría de la lámina (viewBox 1000 × 640) ───────────────────────────────────────────────────
   SPLIT separa la mitad oscura de la salvia. La tarjeta tapa el centro desde y = 170 hasta el borde inferior,
   como en la lámina de referencia; el dominio queda justo encima, entre los cables de entrada y de salida. */
export const LAMINA = { w: 1000, h: 640, split: 510 };
export const CARD = { x: 300, y: 170, w: 420, h: 470 };
const G = {
  outer: [4, 4, 996, 636, 30],
  middle: [116, 44, 884, 596, 14],
  dom: [420, 52, 600, 156, 24],
  domY: 104,
  drv: { x: 30, w: 74, ys: [236, 296, 356, 416] },
  inp: { x: 132, w: 154, y0: 80, dy: 72 },
  out: { x: 732, w: 118, y0: 70, dy: 62 },
  ad: { x: 890, w: 66 },
  chipH: 26,
};
const CROP = '290 0 440 640'; // contenedores estrechos: solo la tarjeta y el dominio, con un filo de cada mitad

function s(tag, attrs = {}, text) {
  const el = document.createElementNS(NS, tag);
  for (const [k, v] of Object.entries(attrs)) el.setAttribute(k, v);
  if (text !== undefined) el.textContent = text;
  return el;
}

/** Una pieza dibujada en las dos mitades de la lámina. */
class Twin {
  constructor(els) { this.els = els; this._ = {}; }
  add(...c) { for (const e of this.els) e.classList.add(...c); return this; }
  remove(...c) { for (const e of this.els) e.classList.remove(...c); return this; }
  toggle(c, force) { for (const e of this.els) e.classList.toggle(c, force); return this; }
  has(c) { return this.els[0].classList.contains(c); }
  text(t) { for (const e of this.els) setText(e, t); return this; }
  css(k, v) { for (const e of this.els) e.style.setProperty(k, v); return this; }
  clear() { for (const e of this.els) e.replaceChildren(); return this; }
}
function tw(parent, tag, attrs = {}, text) {
  return new Twin(parent.els.map((p) => { const el = s(tag, attrs, text); p.append(el); return el; }));
}

function hexagon([x0, y0, x1, y1, c]) {
  const ym = (y0 + y1) / 2;
  return [[x0 + c, y0], [x1 - c, y0], [x1, ym], [x1 - c, y1], [x0 + c, y1], [x0, ym]]
    .map((p) => p.join(',')).join(' ');
}

const nodes = { drv: new Map(), inp: new Map(), out: new Map(), ad: new Map() };
let fig = null;   // Twin raíz de la figura
let wires = null; // Twin de los cables
let dom = null;   // Twin del dominio

function chip(parent, x, y, w, num, label, title) {
  const g = tw(parent, 'g', { class: 'r-node is-idle' });
  const tip = tw(g, 'title', {}, title || label);
  tw(g, 'rect', { x, y, width: w, height: G.chipH });
  const text = tw(g, 'text', { x: x + 7, y: y + 18 });
  const numT = tw(text, 'tspan', { class: 'r-num' }, num === null ? '' : `${num} `);
  const lab = tw(text, 'tspan', {}, label);
  g._ = { x, y, w, tip, lab, num: numT };
  return g;
}

/** Número de referencia grande con su línea guía curva, como en las láminas de patente. */
function refMark(parent, x, y, text, path, anchor = 'start') {
  tw(parent, 'path', { d: path, class: 'r-lead' });
  tw(parent, 'text', { x, y, class: 'r-ref', 'text-anchor': anchor }, text);
}

function build() {
  svg.replaceChildren();
  const { w: W, h: H, split } = LAMINA;
  const defs = s('defs');
  const clipL = s('clipPath', { id: 'lam-l' }); clipL.append(s('rect', { x: 0, y: 0, width: split, height: H }));
  const clipR = s('clipPath', { id: 'lam-r' }); clipR.append(s('rect', { x: split, y: 0, width: W - split, height: H }));
  defs.append(clipL, clipR);
  svg.append(defs,
    s('rect', { x: 0, y: 0, width: split, height: H, class: 'lam-osc' }),
    s('rect', { x: split, y: 0, width: W - split, height: H, class: 'lam-sal' }));

  const L = s('g', { class: 'fig fig--clara', 'clip-path': 'url(#lam-l)' });
  const R = s('g', { class: 'fig fig--oscura', 'clip-path': 'url(#lam-r)' });
  svg.append(L, R);
  fig = new Twin([L, R]);

  // El dibujo: anillo de adaptadores, anillo discontinuo de puertos y números de referencia.
  tw(fig, 'polygon', { points: hexagon(G.outer), class: 'r-band' });
  tw(fig, 'polygon', { points: hexagon(G.middle), class: 'r-band r-band--dash' });
  // 100: anillo de adaptadores · 200: anillo de puertos · 300: dominio (las piezas llevan su propio número).
  refMark(fig, 126, 612, '100', 'M132 604 C 150 606, 162 618, 166 636', 'end');
  refMark(fig, 166, 548, '200', 'M206 556 C 222 566, 228 580, 226 596');
  refMark(fig, 380, 36, '300', 'M386 26 C 410 24, 430 34, 444 52', 'end');
  // Flecha de la petición que entra por la izquierda, como la de la lámina de referencia.
  tw(fig, 'polyline', { points: '14,140 67,140 67,214', class: 'r-arrow' });
  tw(fig, 'polygon', { points: '60,206 74,206 67,226', class: 'r-arrow-h' });
  tw(fig, 'text', { x: 18, y: 130, class: 'r-cap' }, 'PETICIÓN');
  tw(fig, 'text', { x: 0, y: 0, class: 'r-fig', transform: 'translate(985 628) rotate(-90)' }, 'FIG. 1');

  wires = tw(fig, 'g', { class: 'r-wires' });

  // Dominio
  const [dx0, , dx1] = G.dom;
  const cx = (dx0 + dx1) / 2;
  dom = tw(fig, 'g', { class: 'r-domain' });
  tw(dom, 'polygon', { points: hexagon(G.dom), class: 'r-dom' });
  tw(dom, 'polygon', { points: hexagon([G.dom[0] - 7, G.dom[1] - 6, G.dom[2] + 7, G.dom[3] + 6, G.dom[4] + 3]), class: 'r-dom-ring' });
  const domT = tw(dom, 'text', { x: cx, y: 87, 'text-anchor': 'middle', class: 'r-dom-t' });
  tw(domT, 'tspan', { class: 'r-num' }, `${NUM.DOMINIO} `);
  tw(domT, 'tspan', {}, 'DOMINIO');
  tw(dom, 'text', { x: cx, y: 105, 'text-anchor': 'middle', class: 'r-dom-s' }, 'casación · riesgo · asientos');
  dom._.ms = tw(dom, 'text', { x: cx, y: 124, 'text-anchor': 'middle', class: 'r-dom-ms' }, '');
  dom._.why = tw(dom, 'text', { x: cx, y: 142, 'text-anchor': 'middle', class: 'r-dom-why' }, '');

  const g = tw(fig, 'g');
  DRIVING.forEach(([key, label], i) => {
    const y = G.drv.ys[i];
    const n = chip(g, G.drv.x, y, G.drv.w, NUM[key], label, key === 'SIM' ? 'Simulador de market makers' : `Adaptador driving ${key}`);
    n._.ms = tw(g, 'text', { x: G.drv.x, y: y + G.chipH + 14, class: 'r-ms' }, '');
    n._.col = colOf(`drv:${key}`);
    nodes.drv.set(key, n);
  });
  IN_PORTS.forEach((port, i) => {
    const y = G.inp.y0 + i * G.inp.dy;
    const n = chip(g, G.inp.x, y, G.inp.w, NUM[port], short(port), port);
    n._.ms = tw(g, 'text', { x: G.inp.x + G.inp.w, y: y + G.chipH + 14, 'text-anchor': 'end', class: 'r-ms' }, '');
    n._.col = colOf(`in:${port}`);
    nodes.inp.set(port, n);
  });
  OUT_PORTS.forEach((port, i) => {
    const y = G.out.y0 + i * G.out.dy;
    const n = chip(g, G.out.x, y, G.out.w, NUM[port], short(port), port);
    n._.ms = tw(g, 'text', { x: G.out.x, y: y + G.chipH + 14, class: 'r-ms' }, '');
    n._.col = colOf(`out:${port}`);
    nodes.out.set(port, n);
    // Sin placa hasta que una traza revela el adaptador real (nunca un «—» inventado).
    const ad = chip(g, G.ad.x, y, G.ad.w, null, '', `Adaptador de ${port}: aún sin trazar`);
    ad.add('r-unset');
    nodes.ad.set(port, ad);
  });

  // Hueco de la tarjeta perforada (la dibuja tarjeta.js) y marco de la lámina por encima de todo.
  svg.append(s('g', { id: 'tarjeta' }), s('rect', { x: 0.5, y: 0.5, width: W - 1, height: H - 1, class: 'lam-marco' }));
}

/* Lámina entera cuando cabe; en contenedores estrechos se recorta a la tarjeta y la escalera lleva los nombres. */
function fit() {
  const crop = stage.clientWidth < 760;
  stage.classList.toggle('is-crop', crop);
  // Recortada y con sitio (tableta, escritorio estrecho): la tarjeta a la izquierda y la escalera a su lado.
  stage.classList.toggle('is-side', crop && stage.clientWidth >= 620);
  svg.setAttribute('viewBox', crop ? CROP : `0 0 ${LAMINA.w} ${LAMINA.h}`);
}
new ResizeObserver(fit).observe(stage);

/* ── Estado de trazas ──────────────────────────────────────────── */
const traces = new Map(); // traceId → { steps: [], at }
const orderInfo = new Map(); // traceId (= X-Request-Id) → texto del resultado de la orden
const rejectReasons = new Map(); // traceId → código del ProblemDetail (FAT_FINGER, MARKET_HALTED…)

/** Traza de fondo: simulador, consultas Get* o cualquier GET del adaptador driving. */
function isBackground(done, steps = []) {
  if (done.origin === 'SIM' || /^Get/.test(done.rootPort)) return true;
  const d = steps.find((st) => st.layer === 'DRIVING_ADAPTER');
  return !!d && /^GET\b/.test(d.method || '');
}
let current = null;   // traza mostrada
let timers = [];
let lastUserAt = -Infinity;
let lastSimAt = -Infinity;
let lastTrace = null;
let currentPlan = null; // plan de la traza en curso (los golpes pendientes leen su motivo de rechazo)

function clearTimers() { timers.forEach(clearTimeout); timers = []; }

function resetVisual() {
  clearTimers();
  svg.classList.remove('is-sim');
  for (const map of Object.values(nodes)) {
    for (const n of map.values()) {
      n.remove('on', 'err');
      n.add('is-idle'); // en reposo todo vuelve a línea: solo se enciende lo que toca esta traza
      n._.ms?.remove('on');
    }
  }
  dom.remove('on', 'err');
  dom._.ms.text('');
  dom._.why.text('');
  wires.clear();
}

function wire(points) {
  const poly = tw(wires, 'polyline', { points: points.map((p) => p.join(',')).join(' '), class: 'r-wire-on' });
  let len = 0;
  for (let i = 1; i < points.length; i++) len += Math.hypot(points[i][0] - points[i - 1][0], points[i][1] - points[i - 1][1]);
  poly.css('--len', Math.ceil(len));
  return poly;
}

const cy = (n) => n._.y + G.chipH / 2;

/** Construye la lista de «golpes» de la traza, ya ordenada por step. */
function plan(trace) {
  const steps = [...trace.steps].sort((a, b) => a.step - b.step);
  const done = trace.completed;
  const sim = isBackground(done, steps);
  const beats = [];

  const driving = steps.find((st) => st.layer === 'DRIVING_ADAPTER');
  const inStep = steps.find((st) => st.layer === 'PORT_IN');
  const outs = steps.filter((st) => st.layer === 'PORT_OUT');

  const drvKey = driving ? (nodes.drv.has(driving.port) ? driving.port : 'REST') : 'SIM';
  const drvNode = nodes.drv.get(drvKey) || nodes.drv.get('SIM');
  const inNode = inStep ? (nodes.inp.get(inStep.port) || adoptIn(inStep.port)) : null;

  beats.push({ kind: 'drv', node: drvNode, step: driving, label: driving ? driving.port : 'SIM' });
  if (inNode) beats.push({ kind: 'in', node: inNode, step: inStep, from: drvNode });
  beats.push({ kind: 'dom', from: inNode });

  const agg = new Map();
  const outBeats = [];
  for (const st of outs) {
    const a = agg.get(st.port) || { n: 0, total: 0, err: false };
    a.n += 1; a.total += Number(st.durationMs) || 0; a.err ||= st.outcome === 'ERROR';
    agg.set(st.port, a);
    outBeats.push({ kind: 'out', node: nodes.out.get(st.port) || adoptOut(st.port), step: st, agg: { ...a } });
  }
  if (outBeats.length > 24) {
    // Trazas enormes (p. ej. pausar los market makers cancela cientos de órdenes): un golpe por puerto,
    // en el orden de su primer step, con el total final. El descenso no pasa de ~1,5 s.
    const firsts = new Map();
    for (const b of outBeats) if (!firsts.has(b.step.port)) firsts.set(b.step.port, b);
    for (const b of firsts.values()) beats.push({ ...b, agg: agg.get(b.step.port), grouped: true });
  } else {
    beats.push(...outBeats);
  }
  const lastOut = beats.filter((b) => b.kind === 'out').pop();
  if (lastOut) lastOut.last = true;
  const rejected = inStep?.outcome === 'ERROR';
  return { steps, sim, beats, driving, inStep, outs, done, rejected, reason: rejectReasons.get(trace.id) };
}

function adoptIn(port) {
  // Puerto de entrada que no estaba dibujado: reutiliza el último hueco (y su columna) con su nombre real.
  const last = nodes.inp.get(IN_PORTS[IN_PORTS.length - 1]);
  last._.lab.text(short(port));
  last._.tip.text(port);
  nodes.inp.set(port, last);
  return last;
}
function adoptOut(port) {
  const last = nodes.out.get(OUT_PORTS[OUT_PORTS.length - 1]);
  last._.lab.text(short(port));
  last._.tip.text(port);
  nodes.out.set(port, last);
  nodes.ad.set(port, nodes.ad.get(OUT_PORTS[OUT_PORTS.length - 1]));
  return last;
}

function applyBeat(b, p, idx) {
  const domX0 = G.dom[0];
  const domX1 = G.dom[2];
  if (b.kind === 'drv') {
    b.node.remove('is-idle').add('on').toggle('err', techErr(p, b.step));
    if (b.step) { b.node._.ms.text(ms(b.step.durationMs)).add('on'); }
  } else if (b.kind === 'in') {
    const w = wire([[G.drv.x + G.drv.w, cy(b.from)], [118, cy(b.from)], [118, cy(b.node)], [b.node._.x, cy(b.node)]]);
    b.node.remove('is-idle').add('on').toggle('err', techErr(p, b.step));
    b.node._.ms.text(ms(b.step.durationMs)).add('on');
    light(w);
  } else if (b.kind === 'dom') {
    if (b.from) {
      const x = b.from._.x + b.from._.w;
      light(wire([[x, cy(b.from)], [296, cy(b.from)], [296, G.domY], [domX0, G.domY]]));
    }
    dom.add('on').toggle('err', p.rejected);
    dom._.ms.text(ms(p.done.domainMs));
    dom._.why.text(p.rejected ? (p.reason || 'RECHAZO') : '');
  } else if (b.kind === 'out') {
    const n = b.node;
    const first = !n.has('on');
    if (first) light(wire([[domX1, G.domY], [724, G.domY], [724, cy(n)], [n._.x, cy(n)]]));
    n.remove('is-idle').add('on').toggle('err', b.agg.err && !p.rejected);
    n._.ms.text(`${b.agg.n > 1 ? `${b.agg.n}× ` : ''}${ms(b.agg.total)}`).add('on');
    const ad = nodes.ad.get(b.step.port);
    if (ad) {
      ad._.lab.text(adapterFamily(b.step.adapter));
      ad._.tip.text(`${b.step.port} → ${b.step.adapter}`);
      const go = () => {
        if (first) light(wire([[n._.x + n._.w, cy(n)], [ad._.x, cy(ad)]]));
        ad.remove('is-idle', 'r-unset').add('on').toggle('err', b.agg.err && !p.rejected);
      };
      if (state.reducedMotion) go(); else timers.push(setTimeout(go, Math.min(70, p.gap / 2)));
    }
  }
  ladderBeat(b, p);
  emit('trace:beat', cardBeat(b, p, idx));
}

/** Lo que la tarjeta necesita de cada golpe: columna, número de referencia, etiqueta, ms y estado. */
function cardBeat(b, p, idx) {
  const base = { traceId: p.traceId, index: idx, sim: p.sim, kind: b.kind };
  if (b.kind === 'drv') {
    const col = b.node._.col;
    return { ...base, col, num: COLUMNS[col].num, label: b.step ? `Entrada ${b.step.port}` : 'Simulador', ms: b.step ? Number(b.step.durationMs) : null, stamp: clock(p.t0), err: techErr(p, b.step), calls: 1 };
  }
  if (b.kind === 'in') {
    const col = b.node._.col;
    return { ...base, col, num: COLUMNS[col].num, label: short(b.step.port), ms: Number(b.step.durationMs), err: techErr(p, b.step), calls: 1 };
  }
  if (b.kind === 'dom') {
    const col = colOf('dom');
    return { ...base, col, num: NUM.DOMINIO, label: p.rejected ? `Dominio · ${p.reason || 'rechazo'}` : 'Dominio', ms: Number(p.done.domainMs), err: p.rejected, calls: 1 };
  }
  const col = b.node._.col;
  const n = b.grouped ? b.agg.n : 1;
  return {
    ...base,
    col,
    num: COLUMNS[col].num,
    label: `${short(b.step.port)}${n > 1 ? ` ×${n}` : ''}`,
    ms: b.grouped ? b.agg.total : Number(b.step.durationMs),
    err: b.step.outcome === 'ERROR' && !p.rejected,
    calls: b.agg.n,
  };
}

/**
 * Rojo en su escalón solo para fallos técnicos. Un rechazo del dominio (422 de riesgo, 409 por halt) sube como
 * excepción por el puerto, la transacción y el adaptador, pero el fallo vive en Dominio: ahí se pinta, y solo ahí.
 */
function techErr(p, step) {
  return step?.outcome === 'ERROR' && !p.rejected;
}

function light(t) {
  if (state.reducedMotion) { t.add('on'); return; }
  requestAnimationFrame(() => requestAnimationFrame(() => t.add('on')));
}

/* ── Pie: qué tocó la traza y cuánto tardó ── */
function caption(p) {
  if (!capEl) return;
  const ports = new Set(p.steps.filter((st) => st.layer !== 'DRIVING_ADAPTER').map((st) => st.port)).size;
  const total = ms(p.done.adapterMs || p.done.totalMs);
  const info = orderInfo.get(p.traceId);
  const adapters = [...new Set(p.outs.map((st) => st.adapter))];
  const fam = adapters.length && adapters.every((a) => a.startsWith('InMemory')) ? ', todos en memoria,'
    : adapters.some((a) => a.startsWith('Jpa')) ? ', con JPA detrás,' : '';
  const puertos = `${ports} ${ports === 1 ? 'puerto' : 'puertos'}`;
  let who;
  if (p.done.origin === 'SIM') who = 'La traza de fondo del simulador';
  else if (info?.orderId) who = `La orden ${info.orderId}`;
  else if (p.sim) who = `La consulta «${short(p.done.rootPort)}»`;
  else who = `La petición «${short(p.done.rootPort)}»`;
  const lead = p.rejected
    ? `${who} se rechazó en el dominio${p.reason ? ` por ${p.reason}` : ''} tras tocar ${puertos} en ${total}.`
    : `${who} tocó ${puertos}${fam} en ${total}.`;
  setText(capEl, `${lead} Cada puerto perfora su columna; la fila es el número de cifras de su latencia en µs.`);
}

/* ── Escalera (vista estrecha y accesible) ─────────────────────── */
function buildLadder(p) {
  const items = [];
  const li = (cls, k, main, m) => h('li', { class: cls }, h('span', { class: 'lk' }, k), h('span', { class: 'lp' }, ...main), h('span', { class: 'lm' }, m));
  const base = p.sim ? 'sim' : '';
  const d = p.driving;
  // La escalera numera cada paso con el número de referencia de su pieza en la lámina (y columna de la tarjeta).
  const numOf = (n) => (n ? String(COLUMNS[n._.col].num) : '');
  const drvNode = nodes.drv.get(d ? (nodes.drv.has(d.port) ? d.port : 'REST') : 'SIM');
  items.push(li(base, numOf(drvNode), d ? [h('b', {}, d.port), ` · ${d.method} · ${d.adapter}`] : [h('b', {}, 'SIM'), ' · simulador'], d ? ms(d.durationMs) : '—'));
  if (p.inStep) {
    items.push(li(base, numOf(nodes.inp.get(p.inStep.port)), [h('b', {}, p.inStep.port), ` · ${p.inStep.adapter}`], ms(p.inStep.durationMs)));
  }
  items.push(li(`${base}${p.rejected ? ' err' : ''}`, String(NUM.DOMINIO), [h('b', {}, 'Dominio'), p.rejected ? ` · rechazo ${p.reason || ''}` : ' · casación, riesgo y asientos'], ms(p.done.domainMs)));
  const seen = new Map();
  for (const st of p.outs) {
    if (seen.has(st.port)) continue;
    const all = p.outs.filter((o) => o.port === st.port);
    const total = all.reduce((a, o) => a + Number(o.durationMs), 0);
    const el = li(`${base}${!p.rejected && all.some((o) => o.outcome === 'ERROR') ? ' err' : ''}`, numOf(nodes.out.get(st.port)), [h('b', {}, st.port), ` → ${st.adapter}${all.length > 1 ? ` · ${all.length} llamadas` : ''}`], ms(total));
    seen.set(st.port, el);
    items.push(el);
  }
  ladder.replaceChildren(...items);
  ladder._map = { drv: items[0], in: p.inStep ? items[1] : null, dom: items[p.inStep ? 2 : 1], out: seen };
}

function ladderBeat(b) {
  const m = ladder._map;
  if (!m) return;
  if (b.kind === 'drv') m.drv?.classList.add('on');
  else if (b.kind === 'in') m.in?.classList.add('on');
  else if (b.kind === 'dom') m.dom?.classList.add('on');
  else if (b.kind === 'out') m.out.get(b.step.port)?.classList.add('on');
}

/* ── Reproducción ───────────────────────────────────────────────── */
function play(trace, mine) {
  const p = plan(trace);
  const occurred = parseIso(trace.completedAt);
  p.t0 = occurred - Number(p.done.adapterMs || p.done.totalMs || 0);
  p.gap = Math.max(45, Math.min(150, 1100 / p.beats.length));

  p.traceId = trace.id;
  resetVisual();
  svg.classList.toggle('is-sim', p.sim);
  buildLadder(p);
  current = trace;
  currentPlan = p;
  lastTrace = { ...p, mine, traceId: trace.id };

  header(trace, p, mine);
  caption(p);

  emit('trace:start', { traceId: trace.id, sim: p.sim, mine, origin: p.done.origin, rootPort: p.done.rootPort });
  const end = () => emit('trace:end', {
    traceId: trace.id, sim: p.sim, mine, rejected: p.rejected, reason: p.reason,
    origin: p.done.origin, rootPort: p.done.rootPort, totalMs: Number(p.done.adapterMs || p.done.totalMs), at: clock(occurred),
  });
  if (state.reducedMotion) {
    p.beats.forEach((b, i) => applyBeat(b, p, i));
    end();
  } else {
    p.beats.forEach((b, i) => { timers.push(setTimeout(() => applyBeat(b, p, i), i * p.gap)); });
    timers.push(setTimeout(end, p.beats.length * p.gap));
  }
  emit('trace', lastTrace);
}

function header(trace, p, mine) {
  const info = orderInfo.get(trace.id);
  if (p.done.origin === 'SIM') {
    setText(idEl, '');
    setText(sumEl, `SIM · ${p.done.rootPort}.${p.done.rootMethod} · muestra 1 de cada 20`);
    return;
  }
  if (info) {
    setText(idEl, info.orderId ? ` · ${info.orderId}` : '');
    setText(sumEl, info.text);
    return;
  }
  setText(idEl, '');
  const d = p.driving;
  const who = p.sim ? ' · consulta de fondo' : mine ? '' : ' · otra sesión';
  setText(sumEl, `${d ? `${d.port} · ${d.method}` : p.done.origin} · ${p.done.rootPort}.${p.done.rootMethod}${who}`);
}

/** El módulo de la ficha avisa con el resultado de cada orden enviada desde aquí. */
on('order-result', ({ requestId, order, problem, replayed }) => {
  let text;
  if (order) {
    const verb = order.side === 'BUY' ? 'compra' : 'vende';
    const px = order.limitPrice ? ` ${money(order.limitPrice)}` : '';
    const tif = order.type === 'LIMIT' && order.tif && order.tif !== 'GTC' ? ` ${order.tif}` : '';
    const st = order.cancelReason ? (REASONS[order.cancelReason] || order.cancelReason) : (STATUS[order.status] || order.status);
    text = `${order.accountId} ${verb} ${qty(order.quantity)} ${order.ticker} ${order.type}${tif}${px} · ${replayed ? 'repetición idempotente' : st}`;
  } else if (problem) {
    text = `${problem.title || 'Error'} · ${problem.code || problem.status}`;
    if (problem.code) rejectReasons.set(requestId, problem.code);
    if (rejectReasons.size > 50) rejectReasons.delete(rejectReasons.keys().next().value);
    if (current?.id === requestId && lastTrace?.rejected) {
      lastTrace.reason = problem.code;
      if (currentPlan) currentPlan.reason = problem.code;
      if (dom.has('on')) dom._.why.text(problem.code);
      emit('trace', lastTrace);
    }
  }
  orderInfo.set(requestId, { orderId: order?.id, text });
  if (orderInfo.size > 50) orderInfo.delete(orderInfo.keys().next().value);
  if (current?.id === requestId) {
    setText(idEl, order?.id ? ` · ${order.id}` : '');
    setText(sumEl, text);
    if (currentPlan) caption(currentPlan);
  }
});

on('sse:port.touched', ({ payload: p }) => {
  let t = traces.get(p.traceId);
  if (!t) { t = { id: p.traceId, steps: [], at: performance.now() }; traces.set(p.traceId, t); }
  t.steps.push(p);
});

on('sse:trace.completed', ({ payload: p, occurredAt }) => {
  const t = traces.get(p.traceId) || { id: p.traceId, steps: [], at: performance.now() };
  traces.delete(p.traceId);
  t.completed = p;
  t.completedAt = occurredAt;
  const now = performance.now();
  const mine = state.myTraces.has(p.traceId);
  // Prioridad: órdenes, cancelaciones y caos de usuario. Las consultas (Get*) y el simulador son trazas de fondo.
  const background = isBackground(p, t.steps);
  if (!background) {
    lastUserAt = now;
    play(t, mine);
  } else if (simToggle.checked && now - lastUserAt > 12000 && now - lastSimAt > 2500) {
    lastSimAt = now;
    play(t, false);
  }
  // Limpieza de trazas huérfanas (sin trace.completed).
  for (const [id, tr] of traces) if (now - tr.at > 10000) traces.delete(id);
});

simToggle.addEventListener('change', () => {
  if (!simToggle.checked && current && isBackground(current.completed, current.steps)) {
    resetVisual();
    emit('trace:clear');
    setText(sumEl, 'Trazas de fondo ocultas: solo se muestran órdenes y caos.');
  }
});

on('reset', () => { orderInfo.clear(); });

export const getLastTrace = () => lastTrace;

build();
fit();
