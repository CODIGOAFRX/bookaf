// La tarjeta perforada: el estado de la traza que enseña la lámina. Sustituye a la antigua cinta.
//
// Una columna por pieza de la figura (su número de referencia va impreso en la fila de números) y una perforación
// cada vez que la traza toca esa pieza. La codificación está escrita en la propia tarjeta y en el pie de la lámina:
//   · filas 0–9: número de cifras de la latencia en microsegundos (0 si no llega a 1 µs). 0,215 ms = 215 µs → fila 3;
//     1,5 ms = 1.500 µs → fila 4. Es una escala logarítmica entera y fija: cuanto más abajo, más tardó.
//   · zona 11: error (en las tarjetas IBM la perforación 11 marcaba el signo negativo).
//   · zona 12: la pieza se llamó más de una vez en la misma traza.
// Los agujeros son agujeros de verdad (una máscara SVG): dejan ver la lámina de debajo, oscura o salvia. En las
// trazas de fondo (simulador y consultas) solo se marcan con línea, sin perforar.
// La línea impresa de arriba interpreta la tarjeta: el último golpe con su latencia en ms y, al acabar, el resumen.
// Es decorativa (el SVG es aria-hidden): la escalera de pasos y el log SSE llevan la misma información en texto.
import { state, on } from './core.js';
import { ms as fmtMs, money, qty } from './format.js';
import { REASONS, STATUS } from './core.js';
import { COLUMNS, CARD } from './corro.js';

const NS = 'http://www.w3.org/2000/svg';
const svg = document.getElementById('ring');
const host = document.getElementById('tarjeta');

const PAD = 14;
const PITCH = (CARD.w - PAD * 2) / COLUMNS.length;
const HOLE = { w: 10, h: 23 };
const MAX_CHARS = 46; // la línea impresa es monoespaciada: 46 caracteres de VT323 a 21 px caben en la tarjeta

const colX = (i) => CARD.x + PAD + PITCH * (i + 0.5);
/** Centro vertical de cada fila: zonas 12 y 11 arriba, después el 0, la fila de números y del 1 al 9. */
function rowY(row) {
  if (row === 12) return CARD.y + 58;
  if (row === 11) return CARD.y + 90;
  if (row === 0) return CARD.y + 124;
  return CARD.y + 172 + (row - 1) * 31;
}
const NUM_Y = CARD.y + 148;

/** Fila de la latencia: cuántas cifras tiene en microsegundos (0 por debajo de 1 µs, 9 como tope). */
export function rowFor(msValue) {
  const us = Number(msValue) * 1000;
  if (!(us >= 1)) return 0;
  return Math.min(9, Math.floor(Math.log10(us)) + 1);
}

function s(tag, attrs = {}, text) {
  const el = document.createElementNS(NS, tag);
  for (const [k, v] of Object.entries(attrs)) el.setAttribute(k, v);
  if (text !== undefined) el.textContent = text;
  return el;
}

/* ── Construcción ─────────────────────────────────────────────── */
const holes = s('g');
const marks = s('g', { class: 'card__marks' });
const numBg = [];
const numTx = [];
let line = null;

function build() {
  const mask = s('mask', { id: 'tarjeta-agujeros', maskUnits: 'userSpaceOnUse', x: CARD.x, y: CARD.y, width: CARD.w, height: CARD.h });
  mask.append(s('rect', { x: CARD.x, y: CARD.y, width: CARD.w, height: CARD.h, fill: '#fff' }), holes);
  svg.querySelector('defs').append(mask);

  const body = s('g', { class: 'card', mask: 'url(#tarjeta-agujeros)' });
  body.append(s('rect', { x: CARD.x, y: CARD.y, width: CARD.w, height: CARD.h, class: 'card__bg' }));
  line = s('text', { x: CARD.x + PAD, y: CARD.y + 30, class: 'card__line' }, '');
  body.append(line);
  body.append(
    s('text', { x: CARD.x + 7, y: rowY(12) + 4, class: 'card__zone', 'text-anchor': 'middle' }, '12'),
    s('text', { x: CARD.x + 7, y: rowY(11) + 4, class: 'card__zone', 'text-anchor': 'middle' }, '11'),
  );
  // Las cifras impresas de cada fila: un único <text> por fila con una x por columna.
  const xs = COLUMNS.map((_, i) => colX(i).toFixed(1)).join(' ');
  for (let r = 0; r <= 9; r++) {
    body.append(s('text', { x: xs, y: rowY(r) + 8, class: 'card__dig', 'text-anchor': 'middle' }, String(r).repeat(COLUMNS.length)));
  }
  // Fila de números: el número de referencia de cada pieza, con un fondo que se enciende en el golpe actual.
  COLUMNS.forEach((c, i) => {
    const bg = s('rect', { x: colX(i) - PITCH / 2 + 1, y: NUM_Y - 8, width: PITCH - 2, height: 15, class: 'card__nbg' });
    const tx = s('text', { x: colX(i), y: NUM_Y + 4, class: 'card__num', 'text-anchor': 'middle' }, String(c.num));
    numBg.push(bg); numTx.push(tx);
    body.append(bg, tx);
  });
  body.append(s('text', { x: CARD.x + PAD, y: CARD.y + CARD.h - 14, class: 'card__ley' }, 'FILA = CIFRAS DE LA LATENCIA EN µs · 11 ERROR · 12 VARIAS'));
  host.append(body, marks);
  print('Sin traza · pulsa un preset');
}

/* ── Estado ───────────────────────────────────────────────────── */
const punched = new Set();
let hot = -1;
let showing = null; // traceId de la traza que lleva la tarjeta

function print(text) {
  const t = String(text).toUpperCase();
  line.textContent = t.length > MAX_CHARS ? `${t.slice(0, MAX_CHARS - 1)}…` : t;
}

function setHot(col) {
  if (hot >= 0) { numBg[hot].classList.remove('on'); numTx[hot].classList.remove('on'); }
  hot = col;
  if (col >= 0) { numBg[col].classList.add('on'); numTx[col].classList.add('on'); }
}

function clear() {
  holes.replaceChildren();
  marks.replaceChildren();
  punched.clear();
  setHot(-1);
}

/** Perfora (o marca, en las trazas de fondo) la columna en la fila indicada. Un agujero por casilla. */
function punch(col, row, outline) {
  const key = `${col}:${row}`;
  if (punched.has(key)) return;
  punched.add(key);
  const attrs = { x: colX(col) - HOLE.w / 2, y: rowY(row) - HOLE.h / 2, width: HOLE.w, height: HOLE.h, rx: 1.5 };
  if (outline) {
    marks.append(s('rect', { ...attrs, class: 'card__mark' }));
    return;
  }
  const r = s('rect', { ...attrs, fill: '#000', class: 'card__hole' });
  holes.append(r);
  if (!state.reducedMotion) {
    // El golpe de la perforadora: el agujero se abre de arriba abajo en 140 ms, sin rebote.
    r.animate([{ transform: 'scaleY(0.1)' }, { transform: 'scaleY(1)' }], { duration: 140, easing: 'cubic-bezier(0.23, 1, 0.32, 1)' });
  }
}

/* ── Resumen de la orden (lo que antes cerraba la cinta) ─────── */
const results = new Map(); // traceId → { order, trades, problem, replayed } de las órdenes de esta pestaña
let lastEnd = null;

function avgPrice(trades) {
  const q = trades.reduce((a, t) => a + Number(t.quantity), 0);
  const n = trades.reduce((a, t) => a + Number(t.notional), 0);
  return q ? n / q : null;
}

/** «O-7063 · 6 trades · 60 @ 100,35», el motivo del rechazo o, si no es una orden, el puerto con su total. */
function summaryOf(end) {
  const r = results.get(end.traceId);
  if (r?.problem) {
    const code = r.problem.code || end.reason || 'ERROR';
    return `Rechazo ${r.problem.status ? `${r.problem.status} · ` : ''}${code}`;
  }
  if (r?.order) {
    const o = r.order;
    const trades = r.trades || [];
    if (r.replayed) return `${o.id} · repetición idempotente`;
    if (trades.length) return `${o.id} · ${trades.length} ${trades.length === 1 ? 'trade' : 'trades'} · ${qty(o.filled)} @ ${money(avgPrice(trades))}`;
    const st = o.cancelReason ? (REASONS[o.cancelReason] || o.cancelReason) : (STATUS[o.status] || o.status);
    return `${o.id} · ${st}${o.status === 'NEW' && o.limitPrice ? ` · ${qty(o.remaining)} @ ${money(o.limitPrice)}` : ''}`;
  }
  if (end.rejected) return `Rechazo · ${end.reason || 'dominio'} · ${fmtMs(end.totalMs)}`;
  const who = end.origin === 'SIM' ? 'Simulador' : `${end.origin} · ${String(end.rootPort).replace(/UseCase$/, '')}`;
  return `${who} · total ${fmtMs(end.totalMs)}`;
}

on('trace:start', ({ traceId, sim }) => {
  showing = traceId;
  lastEnd = null;
  clear();
  host.classList.toggle('is-sim', !!sim);
  print(`Traza ${traceId.slice(0, 8)}${sim ? ' · de fondo' : ''}`);
});

on('trace:beat', (b) => {
  if (b.traceId !== showing || b.col < 0) return;
  setHot(b.col);
  if (b.ms !== null && b.ms !== undefined) punch(b.col, rowFor(b.ms), b.sim);
  if (b.err) punch(b.col, 11, b.sim);
  if (b.calls > 1) punch(b.col, 12, b.sim);
  print(`${b.num} ${b.label} · ${b.ms === null || b.ms === undefined ? 'sin adaptador' : fmtMs(b.ms)}`);
});

on('trace:end', (end) => {
  if (end.traceId !== showing) return;
  lastEnd = end;
  setHot(-1);
  print(summaryOf(end));
});

on('trace:clear', () => { showing = null; clear(); print('Trazas de fondo ocultas'); });

/* La respuesta HTTP puede llegar antes o después de que acabe la reproducción: si llega tarde, completa el resumen. */
on('order-result', ({ requestId, order, trades, problem, replayed }) => {
  results.set(requestId, { order, trades, problem, replayed });
  if (results.size > 50) results.delete(results.keys().next().value);
  if (lastEnd?.traceId === requestId) print(summaryOf(lastEnd));
});

on('reset', () => { results.clear(); });

build();
