// Núcleo: estado compartido, bus de eventos, cliente HTTP y utilidades de DOM.

/** Ruta base de la app (sirve en «/» y bajo un prefijo como «/proyecto/bookaf/»). */
export const BASE = (() => {
  let p = location.pathname;
  if (!p.endsWith('/') && !/\.[a-z0-9]+$/i.test(p)) p += '/';
  return p.replace(/[^/]*$/, '');
})();

export const ACCOUNT = 'DEMO-1';

/** Estado compartido entre módulos. */
export const state = {
  ticker: 'BKAF',
  tickers: ['BKAF', 'NOVA', 'ORBX'],
  books: {},          // ticker → último snapshot { bids, asks, lastPrice, spread, status, haltedUntil }
  prevLast: {},       // ticker → último precio anterior distinto (para la variación)
  lastTradeAt: {},    // ticker → ms del último trade
  haltedUntil: {},    // ticker → ms de fin del halt (si está detenido)
  haltInfo: {},       // ticker → último payload de market.halted (referencia y disparo)
  lastLiveAt: 0,      // hora local del último evento SSE recibido
  ownChaosAt: 0,      // cuándo lanzó caos esta pestaña (para no anunciar dos veces)
  accounts: {},       // id → AccountDto
  mmEnabled: null,
  system: null,
  integrity: null,
  conn: 'connecting',
  clockOffset: 0,     // hora del servidor − hora local (ms), estimada con los eventos
  myTraces: new Set(),// traceId (= X-Request-Id) de las peticiones hechas desde esta pestaña
  reducedMotion: matchMedia('(prefers-reduced-motion: reduce)').matches,
};

matchMedia('(prefers-reduced-motion: reduce)').addEventListener('change', (e) => { state.reducedMotion = e.matches; });

const bus = new EventTarget();
export function on(type, fn) { bus.addEventListener(type, (e) => fn(e.detail)); }
export function emit(type, detail) { bus.dispatchEvent(new CustomEvent(type, { detail })); }

export const serverNow = () => Date.now() + state.clockOffset;

/** Identificador aleatorio; usa randomUUID cuando hay contexto seguro. */
export function uuid() {
  if (crypto.randomUUID) return crypto.randomUUID();
  const b = crypto.getRandomValues(new Uint8Array(16));
  b[6] = (b[6] & 0x0f) | 0x40; b[8] = (b[8] & 0x3f) | 0x80;
  const h = [...b].map((x) => x.toString(16).padStart(2, '0')).join('');
  return `${h.slice(0, 8)}-${h.slice(8, 12)}-${h.slice(12, 16)}-${h.slice(16, 20)}-${h.slice(20)}`;
}

/** Error de la API con el ProblemDetail (RFC 9457) tal cual llega. */
export class ApiError extends Error {
  constructor(problem, status, requestId) {
    super(problem?.title || `HTTP ${status}`);
    this.problem = problem || {};
    this.status = status;
    this.requestId = problem?.requestId || requestId;
  }
}

/**
 * Llamada a la API. Siempre manda un X-Request-Id propio: el backend lo usa como traceId,
 * así el corro sabe qué traza es la de esta pestaña.
 */
export async function api(path, { method = 'GET', body, headers = {}, signal } = {}) {
  const requestId = headers['X-Request-Id'] || uuid();
  state.myTraces.add(requestId);
  if (state.myTraces.size > 500) state.myTraces.delete(state.myTraces.values().next().value);
  let res;
  try {
    res = await fetch(BASE + path, {
      method,
      signal,
      cache: 'no-store',
      headers: {
        Accept: 'application/json, application/problem+json',
        ...(body !== undefined ? { 'Content-Type': 'application/json' } : {}),
        ...headers,
        'X-Request-Id': requestId,
      },
      body: body !== undefined ? JSON.stringify(body) : undefined,
    });
  } catch (err) {
    if (err.name === 'AbortError') throw err;
    throw new ApiError({
      title: 'Sin conexión con el servidor',
      detail: 'La petición no llegó al backend. Comprueba la conexión; el resto de la pantalla se recupera sola al volver.',
      code: 'NETWORK',
    }, 0, requestId);
  }
  const rid = res.headers.get('X-Request-Id') || requestId;
  const text = await res.text();
  let data = null;
  if (text) { try { data = JSON.parse(text); } catch { data = { detail: text }; } }
  if (!res.ok) throw new ApiError(data, res.status, rid);
  return { data, status: res.status, headers: res.headers, requestId: rid };
}

/** Crea un elemento con atributos e hijos. */
export function h(tag, attrs = {}, ...children) {
  const el = document.createElement(tag);
  for (const [k, v] of Object.entries(attrs)) {
    if (v === null || v === undefined || v === false) continue;
    if (k === 'class') el.className = v;
    else if (k === 'text') el.textContent = v;
    else if (k === 'style') el.setAttribute('style', v);
    else if (k.startsWith('on')) el.addEventListener(k.slice(2), v);
    else el.setAttribute(k, v === true ? '' : v);
  }
  for (const c of children.flat()) {
    if (c === null || c === undefined || c === false) continue;
    el.append(c instanceof Node ? c : document.createTextNode(String(c)));
  }
  return el;
}

/** Escribe texto solo si cambia (evita trabajo de layout innecesario). */
export function setText(el, text) {
  if (el && el.textContent !== text) el.textContent = text;
}

/** Throttle con trailing call. */
export function throttle(fn, wait) {
  let last = 0; let timer = null; let pending = null;
  return (...args) => {
    pending = args;
    const now = performance.now();
    const left = wait - (now - last);
    if (left <= 0) {
      clearTimeout(timer); timer = null; last = now; fn(...pending); pending = null;
    } else if (!timer) {
      timer = setTimeout(() => { last = performance.now(); timer = null; if (pending) { fn(...pending); pending = null; } }, left);
    }
  };
}

/** Agrupa varias llamadas en un único frame. */
export function rafBatch(fn) {
  let queued = false;
  return () => {
    if (queued) return;
    queued = true;
    requestAnimationFrame(() => { queued = false; fn(); });
  };
}

/** Chaqueta de cada cuenta (variable CSS). */
export const JACKETS = {
  'DEMO-1': 'var(--j-demo1)', 'DEMO-2': 'var(--j-demo2)', 'DEMO-3': 'var(--j-demo3)',
  'MM-1': 'var(--j-mm1)', 'MM-2': 'var(--j-mm2)', 'CHAOS-1': 'var(--j-chaos)',
  HOUSE: 'var(--j-house)', SYSTEM: 'var(--j-system)',
};

export function jacket(account) {
  return h('span', { class: 'jk', style: `--jk: ${JACKETS[account] || 'var(--j-mixto)'}`, 'aria-hidden': 'true' });
}

/** Anuncio breve para lectores de pantalla (región polite global). */
let lastAnnounce = '';
export function announce(msg) {
  const el = document.getElementById('announcer');
  if (!el) return;
  let m = msg;
  if (m === lastAnnounce) m += ' ';
  lastAnnounce = m;
  el.textContent = '';
  requestAnimationFrame(() => { el.textContent = m; });
}

/** Textos humanos de los motivos del backend. */
export const REASONS = {
  INSUFFICIENT_BUYING_POWER: 'Poder de compra insuficiente',
  INSUFFICIENT_SHARES: 'No tienes títulos suficientes',
  EXPOSURE_LIMIT: 'Supera el límite de exposición',
  FAT_FINGER: 'Fat-finger: precio demasiado lejos del último',
  NO_REFERENCE_PRICE: 'Sin precio de referencia',
  USER: 'Cancelada por su cuenta',
  IOC_REMAINDER: 'IOC: el resto no casado se cancela',
  FOK_INSUFFICIENT_LIQUIDITY: 'FOK: no hay liquidez para toda la orden, se cancela entera',
  MARKET_NO_LIQUIDITY: 'Market sin liquidez al otro lado',
  MARKET_PROTECTION: 'Protección de precio de la orden market',
  PRICE_BAND: 'Fuera de la banda LULD',
  DEMO_RESET: 'Cancelada por el reinicio de la demo',
  SELF_TRADE_PREVENTION: 'Prevención de autocasación',
};

export const STATUS = {
  NEW: 'En el libro', PARTIALLY_FILLED: 'Ejecutada en parte', FILLED: 'Ejecutada',
  CANCELLED: 'Cancelada', REJECTED: 'Rechazada',
};
