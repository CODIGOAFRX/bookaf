// Capa de datos de mercado: libros, halts, órdenes vivas por cuenta, cuentas y estado del sistema.
import { state, on, emit, api, throttle, serverNow, ACCOUNT } from './core.js';
import { parseIso, priceKey } from './format.js';

/*
 * Órdenes vivas conocidas, para colorear cada nivel con la chaqueta de su cuenta.
 * El libro de la API agrega por precio (sin cuentas), así que el reparto se reconstruye con
 * order.accepted − trade.executed − order.cancelled. Las órdenes anteriores a la carga de la
 * página no se conocen: ese nivel se pinta neutro hasta que sus órdenes se renuevan.
 */
const orders = new Map(); // orderId → { account, ticker, side, price, remaining }

export function levelAccounts(ticker, side, price, quantity) {
  const key = priceKey(price);
  const owners = new Map();
  let known = 0;
  let knownOrders = 0;
  for (const o of orders.values()) {
    if (o.ticker !== ticker || o.side !== side || o.price !== key) continue;
    known += o.remaining;
    knownOrders += 1;
    owners.set(o.account, (owners.get(o.account) || 0) + o.remaining);
  }
  return { accounts: [...owners.keys()].sort(), complete: known === quantity, knownOrders };
}

/*
 * Libros cuyo próximo snapshot es una línea base nueva (tras reconectar el SSE): el precio que el cliente tenía
 * antes del corte puede venir de otra vida del servidor, así que no sirve para calcular la variación.
 */
const rebase = new Set();

function setBook(ticker, snap) {
  const prev = rebase.delete(ticker) ? null : state.books[ticker];
  if (prev && prev.lastPrice && snap.lastPrice && prev.lastPrice !== snap.lastPrice) {
    state.prevLast[ticker] = prev.lastPrice;
  }
  state.books[ticker] = snap;
  const until = snap.status === 'HALTED' && snap.haltedUntil ? parseIso(snap.haltedUntil) : null;
  setHalt(ticker, until);
  emit('book', ticker);
}

function setHalt(ticker, until) {
  const was = state.haltedUntil[ticker] || null;
  const now = Number.isFinite(until) ? until : null;
  if (was === now) return;
  if (now) state.haltedUntil[ticker] = now; else delete state.haltedUntil[ticker];
  emit('halt', ticker);
  ensureTicker();
}

/* Reloj de cuenta atrás: solo late mientras hay algún valor detenido. */
let tickTimer = null;
function ensureTicker() {
  const any = Object.keys(state.haltedUntil).length > 0;
  if (any && !tickTimer) {
    tickTimer = setInterval(() => {
      for (const [t, until] of Object.entries(state.haltedUntil)) {
        // Si el servidor no avisa (evento perdido), se pide el libro al vencer el halt.
        if (serverNow() > until + 2500) refreshBook(t);
      }
      emit('tick');
    }, 250);
  } else if (!any && tickTimer) {
    clearInterval(tickTimer); tickTimer = null; emit('tick');
  }
}

export async function refreshBook(ticker) {
  try {
    const { data } = await api(`api/book/${encodeURIComponent(ticker)}?depth=10`);
    setBook(ticker, data);
  } catch { /* el SSE o el siguiente intento lo arreglarán */ }
}

/** Libro profundo recién pedido (para los presets que calculan cantidades con la profundidad real). */
export async function fetchDeepBook(ticker) {
  const { data } = await api(`api/book/${encodeURIComponent(ticker)}?depth=50`);
  return data;
}

async function refreshLastTrade(ticker) {
  try {
    const { data } = await api(`api/trades?ticker=${encodeURIComponent(ticker)}&limit=1`);
    if (data?.[0]) state.lastTradeAt[ticker] = parseIso(data[0].executedAt);
    else delete state.lastTradeAt[ticker];
    emit('book', ticker);
  } catch { /* opcional */ }
}

export const refreshAccounts = throttle(async () => {
  try {
    const { data } = await api('api/accounts');
    state.accounts = Object.fromEntries(data.map((a) => [a.id, a]));
    emit('accounts');
  } catch { /* se reintenta con el siguiente trade */ }
}, 800);

export const refreshIntegrity = throttle(async () => {
  try {
    const { data } = await api('api/ledger/integrity');
    state.integrity = data;
    emit('integrity', data);
  } catch (err) {
    emit('integrity-error', err);
  }
}, 1200);

export async function refreshMm() {
  try {
    const { data } = await api('api/chaos/market-makers');
    state.mmEnabled = !!data.enabled;
    emit('mm');
  } catch { /* se queda en desconocido */ }
}

export async function loadSystem() {
  try {
    const { data } = await api('api/system/info');
    state.system = data;
    emit('system', data);
  } catch { /* la placa queda en «…» */ }
}

export async function loadTickers() {
  try {
    const { data } = await api('api/tickers');
    if (Array.isArray(data) && data.length) state.tickers = data;
    if (!state.tickers.includes(state.ticker)) state.ticker = state.tickers[0];
  } catch { /* se usan los tres por defecto */ }
  emit('tickers');
}

export async function loadAll() {
  await Promise.all([
    ...state.tickers.map(refreshBook),
    ...state.tickers.map(refreshLastTrade),
    refreshAccounts(), refreshIntegrity(), refreshMm(), loadSystem(),
  ]);
}

/* ── Suscripciones al SSE ─────────────────────────────────────── */

on('sse:book.changed', ({ payload: p }) => setBook(p.ticker, p));

on('sse:market.halted', ({ payload: p }) => { state.haltInfo[p.ticker] = p; setHalt(p.ticker, parseIso(p.until)); });
on('sse:market.resumed', ({ payload: p }) => { setHalt(p.ticker, null); refreshBook(p.ticker); });

on('sse:order.accepted', ({ payload: p }) => {
  if (!p.limitPrice) return; // las market no reposan en el libro
  orders.set(p.orderId, { account: p.accountId, ticker: p.ticker, side: p.side, price: priceKey(p.limitPrice), remaining: Number(p.quantity) });
});

on('sse:order.cancelled', ({ payload: p }) => { orders.delete(p.orderId); });
on('sse:order.rejected', ({ payload: p }) => { orders.delete(p.orderId); });

on('sse:trade.executed', ({ payload: p }) => {
  for (const id of [p.buyOrderId, p.sellOrderId]) {
    const o = orders.get(id);
    if (!o) continue;
    o.remaining -= Number(p.quantity);
    if (o.remaining <= 0) orders.delete(id);
  }
  state.lastTradeAt[p.ticker] = parseIso(p.executedAt);
  emit('trade', p);
  if (p.buyAccount === ACCOUNT || p.sellAccount === ACCOUNT) refreshAccounts();
});

on('sse:ledger.posted', () => refreshIntegrity());

on('sse:demo.reset', () => {
  orders.clear();
  state.prevLast = {};
  state.books = {};
  state.lastTradeAt = {};
  state.haltInfo = {};
  for (const t of Object.keys(state.haltedUntil)) setHalt(t, null);
  emit('reset');
  loadAll();
});

on('resync', () => {
  for (const t of state.tickers) { rebase.add(t); delete state.prevLast[t]; }
  loadAll();
});
