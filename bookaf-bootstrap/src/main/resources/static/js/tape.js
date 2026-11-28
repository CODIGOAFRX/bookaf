// La cinta de cotizaciones: cada puerto que toca la traza mostrada imprime un tramo cuyo ancho ES su duración.
//
// Escala logarítmica, fija y declarada (la misma para todas las trazas, para compararlas a simple vista):
//   ancho = K · log₂(1 + ms / 0,01)   con K = 22 px en escritorio y 14 px en pantallas estrechas.
// Las latencias reales van de 0,002 ms (un puerto en memoria) a cientos de ms (la primera petición con la JVM en frío):
// cinco órdenes de magnitud. Con una escala lineal casi todos los tramos medirían un píxel; con esta, un puerto de
// 0,002 ms mide ~6 px, uno de 0,1 ms ~76 px y uno de 5 ms ~197 px. La regla de la izquierda se dibuja con esta misma
// fórmula (0,01 · 0,1 · 1 · 10 ms), así que la leyenda describe exactamente lo que se pinta.
// Si el texto no cabe en el tramo, el tramo va desnudo: la información completa está en el log SSE y en la escalera
// del hexágono. La cinta es decorativa (aria-hidden) y no anuncia nada.
//
// Escucha los golpes que corro.js reproduce sobre el hexágono («trace:beat»), así la cinta y el hexágono se encienden
// a la vez y obedecen el mismo filtro de «Trazas de fondo».
import { state, on, h } from './core.js';
import { ms as fmtMs, money, qty } from './format.js';
import { REASONS, STATUS } from './core.js';

const BASE_MS = 0.01;
const MIN_W = 3;           // un puerto de 0,001 ms sigue dejando marca
const MAX_SEGMENTS = 60;   // tope de tramos en el DOM: los que salen por la izquierda ya no se ven
const narrow = matchMedia('(max-width: 899.98px)');
const K = () => (narrow.matches ? 14 : 22);

const track = document.getElementById('tape-track');
const scaleEl = document.getElementById('tape-scale');
const results = new Map();     // traceId → { order, trades, problem } de las órdenes de esta pestaña
const summaries = new Map();   // traceId → tramo de resumen ya impreso (para completarlo si la respuesta llega tarde)

let push = null;               // animación de empuje en curso
let hot = null;                // tramo activo (arcilla)
let firstOfTrace = null;       // traceId que aún no ha impreso su primer tramo

/** Ancho en px de una duración en ms: la única fórmula de la cinta (tramos y regla). */
export function widthFor(msValue) {
  const v = Math.max(0, Number(msValue) || 0);
  return Math.max(MIN_W, Math.round(K() * Math.log2(1 + v / BASE_MS)));
}

/** Cifra corta para el sello del tramo: «0,215». */
const msShort = (v) => fmtMs(v).replace(' ms', '');

/* ── Regla de la escala ───────────────────────────────────────── */
function paintScale() {
  const marks = [0.01, 0.1, 1, 10];
  const x = marks.map(widthFor);
  const wRule = x[x.length - 1];
  const label = (m) => String(m).replace('.', ',');
  scaleEl.replaceChildren(
    h('span', { class: 'sc__k' }, 'escala log · ms'),
    h('span', { class: 'sc__rule', style: `width:${wRule}px` },
      ...marks.map((m, i) => h('span', { class: 'sc__tick', style: `left:${x[i]}px` }, h('span', { class: 'sc__n' }, label(m))))),
  );
  scaleEl.style.setProperty('--rule', `${wRule}px`);
}
narrow.addEventListener('change', paintScale);
paintScale();

/** Añade un tramo por la derecha y empuja la cinta: dos saltos de 90 ms, sin interpolar (o al instante). */
function append(li) {
  track.querySelector('.tr--hint')?.remove();
  push?.finish();
  track.append(li);
  while (track.childElementCount > MAX_SEGMENTS) track.firstElementChild.remove();
  dropPartial();
  if (state.reducedMotion) return;
  const d = li.offsetWidth + 2;
  push = track.animate(
    [{ transform: `translateX(${d}px)` }, { transform: 'translateX(0)' }],
    { duration: 180, easing: 'steps(2, end)' },
  );
}

/** Retira por la izquierda los tramos que ya no caben enteros fuera del fundido: nunca asoma un tramo partido. */
function dropPartial() {
  const left = track.parentElement.getBoundingClientRect().left + 56;
  while (track.childElementCount > 1 && track.firstElementChild.getBoundingClientRect().left < left) {
    track.firstElementChild.remove();
  }
}
new ResizeObserver(dropPartial).observe(track.parentElement);

/** El texto solo se queda si cabe: primero cae el nombre, después la cifra. Nunca se ensancha el tramo. */
function fitText(li) {
  const avail = li.clientWidth - 12;
  const t = li.querySelector('.tr__t');
  const n = li.querySelector('.tr__n');
  if (n.scrollWidth > avail + 0.5 && avail < 64) n.remove();
  if (t.scrollWidth > avail + 0.5) t.remove();
  if (!li.querySelector('.tr__t, .tr__n')) li.classList.add('is-bare');
}

function setHot(li) {
  hot?.classList.remove('is-hot');
  hot = li;
  li?.classList.add('is-hot');
}

on('trace:start', ({ traceId }) => {
  firstOfTrace = traceId;
  setHot(null);
});

on('trace:beat', (b) => {
  const w = widthFor(b.ms);
  const li = h('li', { class: 'tr', style: `width:${w}px`, title: `${b.label} · ${b.ms === null ? 'sin adaptador' : fmtMs(b.ms)}` },
    h('span', { class: 'tr__t' }, b.stamp || (b.ms === null ? '—' : msShort(b.ms))),
    h('span', { class: 'tr__n' }, b.label));
  li.classList.toggle('is-bg', !!b.sim);
  li.classList.toggle('is-err', !!b.err);
  if (firstOfTrace === b.traceId) { li.classList.add('is-first'); firstOfTrace = null; }
  append(li);
  fitText(li);
  if (!b.sim && !b.err) setHot(li); else setHot(null);
});

/* ── Tramo de resumen (no es una duración: es la etiqueta de la orden, en tinta) ── */
function avgPrice(trades) {
  const q = trades.reduce((a, t) => a + Number(t.quantity), 0);
  const n = trades.reduce((a, t) => a + Number(t.notional), 0);
  return q ? n / q : null;
}

/** Texto del resumen: «O-7063 · 6 trades · 60 @ 100,35», el motivo del rechazo o, si no es una orden, el puerto. */
function summaryOf(end) {
  const r = results.get(end.traceId);
  if (r?.problem) {
    const code = r.problem.code || end.reason || 'ERROR';
    return { text: `Rechazo ${r.problem.status ? `${r.problem.status} · ` : ''}${code} · ${r.problem.title || REASONS[code] || ''}`.replace(/ · $/, ''), err: true };
  }
  if (r?.order) {
    const o = r.order;
    const trades = r.trades || [];
    if (r.replayed) return { text: `${o.id} · repetición idempotente`, match: false };
    if (trades.length) {
      return { text: `${o.id} · ${trades.length} ${trades.length === 1 ? 'trade' : 'trades'} · ${qty(o.filled)} @ ${money(avgPrice(trades))}`, match: true };
    }
    const st = o.cancelReason ? (REASONS[o.cancelReason] || o.cancelReason) : (STATUS[o.status] || o.status);
    return { text: `${o.id} · ${st}${o.status === 'NEW' && o.limitPrice ? ` · ${qty(o.remaining)} @ ${money(o.limitPrice)}` : ''}` };
  }
  if (end.rejected) return { text: `Rechazo · ${end.reason || 'dominio'}`, err: true };
  const who = end.origin === 'SIM' ? 'Simulador' : `${end.origin} · ${end.rootPort.replace(/UseCase$/, '')}`;
  return { text: `${who} · total ${fmtMs(end.totalMs)}` };
}

function paintSummary(li, sum) {
  li.classList.toggle('is-err', !!sum.err);
  const name = li.querySelector('.tr__n');
  name.replaceChildren(...(sum.match ? [h('span', { class: 'tr__dot' }), sum.text] : [sum.text]));
}

on('trace:end', (end) => {
  setHot(null);
  const sum = summaryOf(end);
  const li = h('li', { class: 'tr is-sum' }, h('span', { class: 'tr__t' }, end.at), h('span', { class: 'tr__n' }));
  li.classList.toggle('is-bg', !!end.sim);
  paintSummary(li, sum);
  append(li);
  summaries.set(end.traceId, li);
  if (summaries.size > 40) summaries.delete(summaries.keys().next().value);
});

/* La respuesta HTTP puede llegar antes o después de que acabe la reproducción: si llega tarde, completa el resumen. */
on('order-result', ({ requestId, order, trades, problem, replayed }) => {
  results.set(requestId, { order, trades, problem, replayed });
  if (results.size > 50) results.delete(results.keys().next().value);
  const li = summaries.get(requestId);
  if (li?.isConnected) paintSummary(li, summaryOf({ traceId: requestId, rejected: !!problem, reason: problem?.code }));
});

on('reset', () => { results.clear(); summaries.clear(); });
