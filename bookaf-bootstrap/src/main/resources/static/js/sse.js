// Conexión SSE a /api/events/stream. Se reconecta sola y lo dice en la barra superior.
import { BASE, state, emit } from './core.js';
import { parseIso } from './format.js';

const TYPES = [
  'order.accepted', 'order.rejected', 'order.cancelled', 'trade.executed',
  'market.halted', 'market.resumed', 'ledger.posted', 'book.changed',
  'chaos.applied', 'demo.reset', 'port.touched', 'trace.completed',
];

let es = null;
let retryTimer = null;
let backoff = 3000;
let hadError = false;
const offsets = [];

function setConn(s) {
  if (state.conn === s) return;
  state.conn = s;
  emit('conn', s);
}

/** Estima el desfase del reloj del servidor con la mejor muestra reciente (la de menor latencia). */
function sampleClock(iso) {
  const t = parseIso(iso);
  if (!Number.isFinite(t)) return;
  offsets.push(t - Date.now());
  if (offsets.length > 60) offsets.shift();
  state.clockOffset = Math.max(...offsets);
}

function handle(e) {
  let env;
  try { env = JSON.parse(e.data); } catch { return; }
  sampleClock(env.occurredAt);
  state.lastLiveAt = Date.now();
  emit('sse', env);
  emit(`sse:${env.type}`, env);
}

export function connect() {
  clearTimeout(retryTimer);
  if (es) es.close();
  setConn(hadError ? 'reconnecting' : 'connecting');
  es = new EventSource(`${BASE}api/events/stream`);
  for (const t of TYPES) es.addEventListener(t, handle);
  es.addEventListener('open', () => {
    backoff = 3000;
    setConn('live');
    // Tras un corte, los snapshots pueden estar viejos: se vuelven a pedir.
    if (hadError) emit('resync');
    hadError = false;
  });
  es.addEventListener('error', () => {
    hadError = true;
    if (es.readyState === EventSource.CLOSED) {
      // El navegador se rindió (p. ej. 5xx): reintento manual con espera creciente.
      setConn('down');
      retryTimer = setTimeout(connect, backoff);
      backoff = Math.min(backoff * 2, 30000);
    } else {
      setConn('reconnecting');
    }
  });
}

// Al volver a la pestaña tras mucho rato, fuerza una resincronización.
document.addEventListener('visibilitychange', () => {
  if (document.visibilityState === 'visible' && es && es.readyState === EventSource.CLOSED) connect();
});
