// Log SSE: últimos ~200 eventos visibles, con pausa y filtro. No es región viva: no satura al lector de pantalla.
// Se guarda un búfer completo (todos los tipos) para poder volver a filtrar sin perder nada.
import { state, on, h, setText } from './core.js';
import { clock, parseIso, money, qty, ms } from './format.js';

const MAX = 200;
const BUFFER = 1500;
const list = document.getElementById('log-list');
const pauseBtn = document.getElementById('log-pause');
const filterEl = document.getElementById('log-filter');
const tickerOnly = document.getElementById('log-ticker');
const countEl = document.getElementById('log-count');
const tickerLbl = document.querySelector('[data-log-ticker]');

let paused = false;
let queue = [];
let held = 0;
let frame = 0;
const buffer = [];

const ORDERS = new Set(['order.accepted', 'order.rejected', 'order.cancelled', 'trade.executed']);
const TRACES = new Set(['port.touched', 'trace.completed']);

function passes(env) {
  const p = env.payload || {};
  if (tickerOnly.checked && p.ticker && p.ticker !== state.ticker) return false;
  switch (filterEl.value) {
    case 'all': return true;
    case 'orders': return ORDERS.has(env.type);
    case 'traces': return TRACES.has(env.type);
    case 'book': return env.type === 'book.changed';
    default:
      // «Lo relevante»: sin book.changed, sin trazas (para eso está su filtro) y sin la recotización de los market makers.
      if (env.type === 'book.changed' || TRACES.has(env.type)) return false;
      if (/^order\.(accepted|cancelled)$/.test(env.type) && /^MM-/.test(p.accountId)) return false;
      return true;
  }
}

function summary(env) {
  const p = env.payload || {};
  switch (env.type) {
    case 'order.accepted': return `${p.orderId} ${p.accountId} ${p.side === 'BUY' ? 'compra' : 'vende'} ${qty(p.quantity)} ${p.ticker} ${p.type}${p.limitPrice ? ` @ ${money(p.limitPrice)}` : ''}`;
    case 'order.rejected': return `${p.orderId} ${p.accountId} ${p.ticker} · ${p.reason}`;
    case 'order.cancelled': return `${p.orderId} ${p.accountId} ${p.ticker} · ${p.reason} · cancela ${qty(p.cancelled)}`;
    case 'trade.executed': return `${p.tradeId} ${p.ticker} ${qty(p.quantity)} @ ${money(p.price)} · ${p.buyAccount} ← ${p.sellAccount}`;
    case 'market.halted': return `${p.ticker} HALTED hasta ${clock(parseIso(p.until)).slice(0, 8)}${p.triggerPrice ? ` · disparo ${money(p.triggerPrice)} sobre ${money(p.referencePrice)}` : ''}`;
    case 'market.resumed': return `${p.ticker} vuelve a OPEN`;
    case 'ledger.posted': return `${p.entryId} · nº ${p.sequence}`;
    case 'book.changed': return `${p.ticker} ${p.status} · bid ${p.bids?.[0] ? money(p.bids[0].price) : '—'} / ask ${p.asks?.[0] ? money(p.asks[0].price) : '—'}`;
    case 'chaos.applied': return `${p.action} ${p.ticker} · ${p.trades} trades${p.haltTriggered ? ' · halt' : ''}`;
    case 'demo.reset': return `demo restaurada · ${p.accounts} cuentas`;
    case 'port.touched': return `${p.origin} #${p.step} ${p.port}.${p.method} → ${p.adapter} ${ms(p.durationMs)}${p.outcome === 'ERROR' ? ' ERROR' : ''}`;
    case 'trace.completed': return `${p.origin} ${p.rootPort}.${p.rootMethod} · total ${ms(p.totalMs)} · dominio ${ms(p.domainMs)}`;
    default: return '';
  }
}

function row(env) {
  const p = env.payload || {};
  const mine = state.myTraces.has(p.traceId) || p.accountId === 'DEMO-1' || p.buyAccount === 'DEMO-1' || p.sellAccount === 'DEMO-1';
  return h('li', { class: mine ? 'user' : '' },
    h('span', { class: 'lt' }, clock(parseIso(env.occurredAt))), ' ',
    h('span', { class: 'ly' }, env.type), ' ', summary(env));
}

function emptyState() {
  if (list.childElementCount) return;
  list.append(h('li', { class: 'log__empty' }, 'Nada que mostrar con este filtro todavía. Lanza un preset o cambia el filtro.'));
}

function flush() {
  frame = 0;
  if (!queue.length) { emptyState(); paintCount(); return; }
  list.querySelector('.log__empty')?.remove();
  const frag = document.createDocumentFragment();
  for (let i = queue.length - 1; i >= 0; i--) frag.append(row(queue[i])); // lo más nuevo arriba
  queue = [];
  list.prepend(frag);
  while (list.childElementCount > MAX) list.lastElementChild.remove();
  paintCount();
}

function paintCount() {
  const n = list.querySelectorAll('li:not(.log__empty)').length;
  setText(countEl, paused ? `en pausa · ${held} nuevos sin mostrar` : `${n} de ${MAX} máx.`);
}

on('sse', (env) => {
  buffer.push(env);
  if (buffer.length > BUFFER) buffer.shift();
  if (!passes(env)) return;
  if (paused) { held++; if (held % 10 === 1) paintCount(); return; }
  queue.push(env);
  if (queue.length > MAX) queue.splice(0, queue.length - MAX);
  if (!frame) frame = requestAnimationFrame(flush);
});

/** Vuelve a filtrar el búfer completo (al cambiar de filtro, de ticker o al reanudar). */
function rebuild() {
  queue = buffer.filter(passes).slice(-MAX);
  list.replaceChildren();
  flush();
}

pauseBtn.addEventListener('click', () => {
  paused = !paused;
  setText(pauseBtn, paused ? 'Reanudar' : 'Pausar');
  if (!paused) { held = 0; rebuild(); }
  paintCount();
});
filterEl.addEventListener('change', () => { held = 0; rebuild(); });
tickerOnly.addEventListener('change', rebuild);
on('ticker', () => { setText(tickerLbl, state.ticker); rebuild(); });
emptyState();
paintCount();
