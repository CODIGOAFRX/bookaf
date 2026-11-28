// La traza sobre el hexágono: cada petición baja escalón a escalón por la arquitectura hexagonal.
// ENTRADA (adaptador driving) → PUERTO IN (aplicación) → DOMINIO → PUERTOS OUT → ADAPTADORES DRIVEN.
// Cada golpe que enciende un puerto se emite también como «trace:beat»: la cinta (tape.js) imprime ese tramo.
import { state, on, emit, h, setText } from './core.js';
import { ms, clock, parseIso, money, qty } from './format.js';
import { STATUS, REASONS } from './core.js';

const NS = 'http://www.w3.org/2000/svg';
const svg = document.getElementById('ring');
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
  return adapter.length > 12 ? `${adapter.slice(0, 11)}…` : adapter;
}

/* ── Geometría (viewBox 760 × 470): tres hexágonos con el mismo centro (x = 380, y = 235) ─
   Hexágonos de lados planos arriba y abajo; c es lo que entra cada vértice lateral. Las fichas
   quedan dentro de su anillo (comprobado vértice a vértice con estos números). */
const G = {
  outer: [4, 6, 756, 464, 28],
  middle: [124, 40, 636, 430, 20],
  inner: [314, 150, 446, 320, 26],
  domY: 235,
  drv: { x: 22, w: 94, y0: 140, dy: 56 },
  inp: { x: 142, w: 150, y0: 100, dy: 52 },
  out: { x: 460, w: 156, y0: 92, dy: 40 },
  ad: { x: 640, w: 94 },
  chipH: 26,
};

function s(tag, attrs = {}, text) {
  const el = document.createElementNS(NS, tag);
  for (const [k, v] of Object.entries(attrs)) el.setAttribute(k, v);
  if (text !== undefined) el.textContent = text;
  return el;
}

function hexagon([x0, y0, x1, y1, c]) {
  const ym = (y0 + y1) / 2;
  return [[x0 + c, y0], [x1 - c, y0], [x1, ym], [x1 - c, y1], [x0 + c, y1], [x0, ym]]
    .map((p) => p.join(',')).join(' ');
}

const nodes = { drv: new Map(), inp: new Map(), out: new Map(), ad: new Map() };

function chip(group, x, y, w, label, title) {
  const g = s('g', { class: 'r-node is-idle' });
  const tip = s('title', {}, title || label);
  const rect = s('rect', { x, y, width: w, height: G.chipH });
  const text = s('text', { x: x + 8, y: y + 18 }, label);
  g.append(tip, rect, text);
  g._ = { x, y, w, text, rect, tip };
  group.append(g);
  return g;
}

function build() {
  svg.replaceChildren();
  svg.append(
    s('polygon', { points: hexagon(G.outer), class: 'r-band' }),
    s('polygon', { points: hexagon(G.middle), class: 'r-band r-band--dash' }),
  );
  // Sin rótulos de anillo: la forma ya dice entrada a la izquierda, salida a la derecha y dominio en el centro.
  const cx = (G.inner[0] + G.inner[2]) / 2;

  const wires = s('g', { class: 'r-wires' });
  svg.append(wires);
  svg._wires = wires;

  // Dominio
  const dom = s('g', { class: 'r-domain' });
  dom.append(
    s('polygon', { points: hexagon(G.inner), class: 'r-dom' }),
    s('polygon', { points: hexagon([G.inner[0] - 7, G.inner[1] - 6, G.inner[2] + 7, G.inner[3] + 6, G.inner[4] + 3]), class: 'r-dom-ring' }),
    s('text', { x: cx, y: 204, 'text-anchor': 'middle', class: 'r-dom-t' }, 'DOMINIO'),
    s('text', { x: cx, y: 226, 'text-anchor': 'middle', class: 'r-dom-s' }, 'casación · riesgo'),
    s('text', { x: cx, y: 244, 'text-anchor': 'middle', class: 'r-dom-s' }, 'breaker · asientos'),
  );
  const domMs = s('text', { x: cx, y: 272, 'text-anchor': 'middle', class: 'r-dom-ms' }, '');
  const domWhy = s('text', { x: cx, y: 294, 'text-anchor': 'middle', class: 'r-dom-why' }, '');
  dom.append(domMs, domWhy);
  dom._ = { ms: domMs, why: domWhy };
  svg.append(dom);
  svg._dom = dom;

  const g = s('g');
  svg.append(g);
  DRIVING.forEach(([key, label], i) => {
    const y = G.drv.y0 + i * G.drv.dy;
    const n = chip(g, G.drv.x, y, G.drv.w, label, key === 'SIM' ? 'Simulador de market makers' : `Adaptador driving ${key}`);
    const t = s('text', { x: G.drv.x + G.drv.w / 2, y: y + G.chipH + 15, 'text-anchor': 'middle', class: 'r-ms' }, '');
    g.append(t); n._.ms = t;
    nodes.drv.set(key, n);
  });
  IN_PORTS.forEach((port, i) => {
    const y = G.inp.y0 + i * G.inp.dy;
    const n = chip(g, G.inp.x, y, G.inp.w, short(port), port);
    const t = s('text', { x: G.inp.x + G.inp.w, y: y + G.chipH + 15, 'text-anchor': 'end', class: 'r-ms' }, '');
    g.append(t); n._.ms = t;
    nodes.inp.set(port, n);
  });
  OUT_PORTS.forEach((port, i) => {
    const y = G.out.y0 + i * G.out.dy;
    const n = chip(g, G.out.x, y, G.out.w, short(port), port);
    n.classList.add('r-node--out'); // etiqueta y cifra comparten la ficha: un punto menos para que no se pisen
    const t = s('text', { x: G.out.x + G.out.w - 6, y: y + 18, 'text-anchor': 'end', class: 'r-ms r-ms--in' }, '');
    g.append(t); n._.ms = t;
    nodes.out.set(port, n);
    // Sin placa hasta que una traza revela el adaptador real (nunca un «—» inventado).
    const ad = chip(g, G.ad.x, y, G.ad.w, '', `Adaptador de ${port}: aún sin trazar`);
    ad.classList.add('r-unset');
    nodes.ad.set(port, ad);
  });
}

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
      n.classList.remove('on', 'err');
      n.classList.add('is-idle'); // en reposo todo vuelve a filete: solo se enciende lo que toca esta traza
      if (n._.ms) n._.ms.classList.remove('on');
    }
  }
  svg._dom.classList.remove('on', 'err');
  setText(svg._dom._.ms, '');
  setText(svg._dom._.why, '');
  svg._wires.replaceChildren();
}

function wire(points) {
  const poly = s('polyline', { points: points.map((p) => p.join(',')).join(' '), class: 'r-wire-on' });
  let len = 0;
  for (let i = 1; i < points.length; i++) len += Math.hypot(points[i][0] - points[i - 1][0], points[i][1] - points[i - 1][1]);
  poly.style.setProperty('--len', Math.ceil(len));
  svg._wires.append(poly);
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
  // Puerto de entrada que no estaba dibujado: reutiliza el último hueco con su nombre real.
  const last = nodes.inp.get(IN_PORTS[IN_PORTS.length - 1]);
  setText(last._.text, short(port));
  setText(last._.tip, port);
  nodes.inp.set(port, last);
  return last;
}
function adoptOut(port) {
  const last = nodes.out.get(OUT_PORTS[OUT_PORTS.length - 1]);
  setText(last._.text, short(port));
  setText(last._.tip, port);
  nodes.out.set(port, last);
  nodes.ad.set(port, nodes.ad.get(OUT_PORTS[OUT_PORTS.length - 1]));
  return last;
}

function applyBeat(b, p, idx) {
  const domX0 = G.inner[0];
  const domX1 = G.inner[2];
  if (b.kind === 'drv') {
    b.node.classList.remove('is-idle');
    b.node.classList.add('on');
    b.node.classList.toggle('err', techErr(p, b.step));
    if (b.step) { setText(b.node._.ms, ms(b.step.durationMs)); b.node._.ms.classList.add('on'); }
  } else if (b.kind === 'in') {
    const w = wire([[G.drv.x + G.drv.w, cy(b.from)], [G.middle[0], cy(b.from)], [G.middle[0], cy(b.node)], [b.node._.x, cy(b.node)]]);
    b.node.classList.remove('is-idle');
    b.node.classList.add('on');
    b.node.classList.toggle('err', techErr(p, b.step));
    setText(b.node._.ms, ms(b.step.durationMs)); b.node._.ms.classList.add('on');
    light(w);
  } else if (b.kind === 'dom') {
    if (b.from) {
      const x = b.from._.x + b.from._.w;
      light(wire([[x, cy(b.from)], [x + 10, cy(b.from)], [x + 10, G.domY], [domX0, G.domY]]));
    }
    svg._dom.classList.add('on');
    svg._dom.classList.toggle('err', p.rejected);
    setText(svg._dom._.ms, ms(p.done.domainMs));
    setText(svg._dom._.why, p.rejected ? (p.reason || 'RECHAZO') : '');
  } else if (b.kind === 'out') {
    const n = b.node;
    const first = !n.classList.contains('on');
    if (first) light(wire([[domX1, G.domY], [domX1 + 7, G.domY], [domX1 + 7, cy(n)], [n._.x, cy(n)]]));
    n.classList.remove('is-idle');
    n.classList.add('on');
    n.classList.toggle('err', b.agg.err && !p.rejected);
    setText(n._.ms, `${b.agg.n > 1 ? `${b.agg.n}× ` : ''}${ms(b.agg.total).replace(' ms', '')}`);
    n._.ms.classList.add('on');
    const ad = nodes.ad.get(b.step.port);
    if (ad) {
      setText(ad._.text, adapterFamily(b.step.adapter));
      setText(ad._.tip, `${b.step.port} → ${b.step.adapter}`);
      const go = () => {
        if (first) light(wire([[n._.x + n._.w, cy(n)], [ad._.x, cy(ad)]]));
        ad.classList.remove('is-idle', 'r-unset');
        ad.classList.add('on');
        ad.classList.toggle('err', b.agg.err && !p.rejected);
      };
      if (state.reducedMotion) go(); else timers.push(setTimeout(go, Math.min(70, p.gap / 2)));
    }
  }
  ladderBeat(b, p);
  miniBeat(b, p);
  emit('trace:beat', tapeBeat(b, p, idx));
}

/** Lo que la cinta necesita de cada golpe: etiqueta en español, ms y estado. */
function tapeBeat(b, p, idx) {
  const base = { traceId: p.traceId, index: idx, sim: p.sim, kind: b.kind };
  if (b.kind === 'drv') {
    return { ...base, label: b.step ? `Entrada ${b.step.port}` : 'Simulador', ms: b.step ? Number(b.step.durationMs) : null, stamp: clock(p.t0), err: techErr(p, b.step) };
  }
  if (b.kind === 'in') return { ...base, label: short(b.step.port), ms: Number(b.step.durationMs), err: techErr(p, b.step) };
  if (b.kind === 'dom') {
    return { ...base, label: p.rejected ? `Dominio · ${p.reason || 'rechazo'}` : 'Dominio', ms: Number(p.done.domainMs), err: p.rejected };
  }
  const n = b.grouped ? b.agg.n : 1;
  return {
    ...base,
    label: `${short(b.step.port)}${n > 1 ? ` ×${n}` : ''}`,
    ms: b.grouped ? b.agg.total : Number(b.step.durationMs),
    err: b.step.outcome === 'ERROR' && !p.rejected,
  };
}

/**
 * Rojo en su escalón solo para fallos técnicos. Un rechazo del dominio (422 de riesgo, 409 por halt) sube como
 * excepción por el puerto, la transacción y el adaptador, pero el fallo vive en Dominio: ahí se pinta, y solo ahí.
 */
function techErr(p, step) {
  return step?.outcome === 'ERROR' && !p.rejected;
}

function light(el) {
  if (state.reducedMotion) { el.classList.add('on'); return; }
  requestAnimationFrame(() => requestAnimationFrame(() => el.classList.add('on')));
}

/* ── Pie en serif: qué tocó la traza y cuánto tardó (lo que antes contaban los sellos) ── */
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
  setText(capEl, `${lead} Cada tramo de la cinta mide lo que tardó.`);
}

/* ── Hexágono compacto (columnas estrechas): solo los puertos que toca la traza, sin rótulos ──
   viewBox 300 × 190, mismos tres anillos con el centro en y = 95. Encima de la escalera, que lleva el texto. */
const mini = document.getElementById('ring-mini');
const M = { outer: [4, 4, 296, 186, 30], middle: [48, 26, 252, 164, 22], inner: [118, 66, 182, 124, 16], y: 95, drv: 27, inp: 84, out: 206, ad: 266, half: 5 };

function miniWire(parent, pts) {
  const poly = s('polyline', { points: pts.map((q) => q.join(',')).join(' '), class: 'r-wire-on' });
  let len = 0;
  for (let i = 1; i < pts.length; i++) len += Math.hypot(pts[i][0] - pts[i - 1][0], pts[i][1] - pts[i - 1][1]);
  poly.style.setProperty('--len', Math.ceil(len));
  parent.append(poly);
  return poly;
}
function miniNode(parent, x, y) {
  const r = s('rect', { x: x - M.half, y: y - M.half, width: M.half * 2, height: M.half * 2, class: 'm-node' });
  parent.append(r);
  return r;
}

function miniBuild(p) {
  if (!mini) return;
  mini.replaceChildren();
  mini.classList.toggle('is-sim', p.sim);
  const wires = s('g');
  const nodesG = s('g');
  const dom = s('g', { class: 'r-domain' });
  dom.append(
    s('polygon', { points: hexagon(M.inner), class: 'r-dom' }),
    s('polygon', { points: hexagon([M.inner[0] - 6, M.inner[1] - 5, M.inner[2] + 6, M.inner[3] + 5, M.inner[4] + 3]), class: 'r-dom-ring' }),
  );
  mini.append(
    s('polygon', { points: hexagon(M.outer), class: 'r-band' }),
    s('polygon', { points: hexagon(M.middle), class: 'r-band r-band--dash' }),
    wires, dom, nodesG,
  );
  const y = M.y;
  const m = { dom, out: new Map() };
  m.drv = miniNode(nodesG, M.drv, y);
  if (p.inStep) {
    m.inWire = miniWire(wires, [[M.drv + M.half, y], [M.inp - M.half, y]]);
    m.inp = miniNode(nodesG, M.inp, y);
    m.domWire = miniWire(wires, [[M.inp + M.half, y], [M.inner[0], y]]);
  } else {
    m.domWire = miniWire(wires, [[M.drv + M.half, y], [M.inner[0], y]]);
  }
  const ports = [...new Set(p.outs.map((st) => st.port))].slice(0, 8);
  const step = ports.length > 1 ? Math.min(18, 104 / (ports.length - 1)) : 0;
  ports.forEach((port, i) => {
    const py = Math.round(y + (i - (ports.length - 1) / 2) * step);
    m.out.set(port, {
      wire: miniWire(wires, [[M.inner[2], y], [M.inner[2] + 12, y], [M.inner[2] + 12, py], [M.out - M.half, py]]),
      node: miniNode(nodesG, M.out, py),
      adWire: miniWire(wires, [[M.out + M.half, py], [M.ad - M.half, py]]),
      ad: miniNode(nodesG, M.ad, py),
    });
  });
  mini._m = m;
}

function miniBeat(b, p) {
  const m = mini?._m;
  if (!m) return;
  const on = (el, err = false) => { if (!el) return; el.classList.add('on'); el.classList.toggle('err', err); };
  if (b.kind === 'drv') on(m.drv, techErr(p, b.step));
  else if (b.kind === 'in') { light(m.inWire); on(m.inp, techErr(p, b.step)); }
  else if (b.kind === 'dom') { light(m.domWire); m.dom.classList.add('on'); m.dom.classList.toggle('err', p.rejected); }
  else if (b.kind === 'out') {
    const o = m.out.get(b.step.port);
    if (!o || o.node.classList.contains('on')) return;
    light(o.wire); on(o.node, b.agg.err && !p.rejected);
    light(o.adWire); on(o.ad, b.agg.err && !p.rejected);
  }
}

/* ── Escalera (vista móvil y accesible) ─────────────────────────── */
function buildLadder(p) {
  const items = [];
  const li = (cls, k, main, m) => h('li', { class: cls }, h('span', { class: 'lk' }, k), h('span', { class: 'lp' }, ...main), h('span', { class: 'lm' }, m));
  const base = p.sim ? 'sim' : '';
  const d = p.driving;
  items.push(li(base, '1', d ? [h('b', {}, d.port), ` · ${d.method} · ${d.adapter}`] : [h('b', {}, 'SIM'), ' · simulador'], d ? ms(d.durationMs) : '—'));
  if (p.inStep) items.push(li(base, '2', [h('b', {}, p.inStep.port), ` · ${p.inStep.adapter}`], ms(p.inStep.durationMs)));
  items.push(li(`${base}${p.rejected ? ' err' : ''}`, '3', [h('b', {}, 'Dominio'), p.rejected ? ` · rechazo ${p.reason || ''}` : ' · casación, riesgo y asientos'], ms(p.done.domainMs)));
  const seen = new Map();
  for (const st of p.outs) {
    if (seen.has(st.port)) continue;
    const all = p.outs.filter((o) => o.port === st.port);
    const total = all.reduce((a, o) => a + Number(o.durationMs), 0);
    const el = li(`${base}${!p.rejected && all.some((o) => o.outcome === 'ERROR') ? ' err' : ''}`, '4', [h('b', {}, st.port), ` → ${st.adapter}${all.length > 1 ? ` · ${all.length} llamadas` : ''}`], ms(total));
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
  miniBuild(p);
  current = trace;
  currentPlan = p;
  lastTrace = { ...p, mine, traceId: trace.id };

  header(trace, p, mine);
  caption(p);

  emit('trace:start', { traceId: trace.id, sim: p.sim, mine });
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
      if (svg._dom.classList.contains('on')) setText(svg._dom._.why, problem.code);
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
    setText(sumEl, 'Trazas de fondo ocultas: solo se muestran órdenes y caos.');
  }
});

on('reset', () => { orderInfo.clear(); });

export const getLastTrace = () => lastTrace;

build();
