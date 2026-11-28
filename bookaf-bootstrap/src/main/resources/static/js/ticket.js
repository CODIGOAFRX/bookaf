// Ficha de orden y presets de 1 clic. Todo va contra la API real; los errores muestran el ProblemDetail.
import { state, on, emit, api, ApiError, h, setText, ACCOUNT, REASONS, STATUS, uuid } from './core.js';
import { money, qty, normalizePrice, toCents, fromCents, toCentsBig, fromCentsBig, hms, parseIso } from './format.js';
import { refreshAccounts, fetchDeepBook } from './market.js';

const form = document.getElementById('order-form');
const typeEl = document.getElementById('f-type');
const priceEl = document.getElementById('f-price');
const qtyEl = document.getElementById('f-qty');
const keyEl = document.getElementById('f-key');
const tifEl = document.getElementById('f-tif');
const sendBtn = document.getElementById('send');
const amountEl = sendBtn.querySelector('[data-amount]');
const resultEl = document.getElementById('result');
const cashEl = document.querySelector('#wallet [data-cash]');
const posEl = document.querySelector('#wallet [data-pos]');
const walletTicker = document.querySelector('[data-wallet-ticker]');
const presetBtns = [...document.querySelectorAll('[data-preset]')];
const sendLabel = sendBtn.querySelector('[data-send-label]');

/** Tope de títulos por orden: muy por encima de cualquier libro de la demo y lejos del límite de Number. */
const MAX_QTY = 1_000_000_000;

let priceAuto = true;     // el precio lo puso la app (se recoloca al cambiar de ticker)
let lastSent = null;      // { body, key } de la última orden enviada, para el preset 5
let busy = false;
const done = new Set();

/* ── Clave de idempotencia ─────────────────────────────────────── */
const newKey = () => `demo1-${uuid().slice(0, 13)}`;
keyEl.value = newKey();
document.getElementById('key-regen').addEventListener('click', () => { keyEl.value = newKey(); keyEl.focus(); });

/* ── Campos dependientes ───────────────────────────────────────── */
const side = () => form.elements.side.value;

function syncType() {
  const t = typeEl.value;
  const market = t === 'MARKET';
  priceEl.disabled = market;
  // Corto a propósito: bajo la etiqueta «Precio (€)» se entiende, y cabe en la media columna a 1440 px.
  priceEl.placeholder = market ? 'a mercado' : '';
  if (market) { clearErr(priceEl); priceEl.value = ''; priceAuto = true; } else if (!priceEl.value) { autoPrice(); }
  setText(tifEl, { LIMIT: 'GTC', MARKET: 'IOC', IOC: 'IOC', FOK: 'FOK' }[t]);
  syncAmount();
}

function bestFor(ticker, s) {
  const b = state.books[ticker];
  if (!b) return null;
  return s === 'BUY' ? b.bids[0]?.price : b.asks[0]?.price;
}

function autoPrice() {
  if (!priceAuto || typeEl.value === 'MARKET') return;
  const p = bestFor(state.ticker, side()) || state.books[state.ticker]?.lastPrice;
  if (p) { priceEl.value = money(p).replace(/\./g, ''); clearErr(priceEl); }
  syncAmount();
}

/** Cantidad del formulario → { value } o { error } con el mensaje para el usuario. */
function parseQty(raw) {
  const v = String(raw ?? '').trim();
  if (!/^\d+$/.test(v) || BigInt(v) === 0n) return { error: 'La cantidad es un número entero de títulos mayor que cero.' };
  if (BigInt(v) > BigInt(MAX_QTY)) return { error: `Como máximo ${qty(MAX_QTY)} títulos por orden.` };
  return { value: Number(v) };
}

/*
 * El «·» entre la etiqueta y el importe solo tiene sentido en una línea. Se mide siempre en el estado base
 * (con separador y con salto permitido): así la decisión no oscila al quitar el separador.
 */
function fitSend() {
  sendBtn.classList.remove('is-stacked');
  const stacked = amountEl.textContent !== '' && amountEl.offsetTop > sendLabel.offsetTop + 1;
  sendBtn.classList.toggle('is-stacked', stacked);
}
new ResizeObserver(fitSend).observe(sendBtn);

function syncAmount() {
  const { value: q } = parseQty(qtyEl.value);
  let px = typeEl.value === 'MARKET' ? null : normalizePrice(priceEl.value);
  if (typeEl.value === 'MARKET') {
    const b = state.books[state.ticker];
    px = side() === 'BUY' ? b?.asks[0]?.price : b?.bids[0]?.price;
  }
  const cents = px ? toCentsBig(px) : null;
  if (q && cents !== null) {
    // Céntimos BigInt: exacto aunque cantidad × precio pase de 2⁵³.
    const est = fromCentsBig(BigInt(q) * cents);
    setText(amountEl, `${typeEl.value === 'MARKET' ? '≈ ' : ''}${money(est)} €`);
  } else {
    setText(amountEl, '');
  }
  setText(sendLabel, side() === 'BUY' ? 'Enviar compra' : 'Enviar venta');
  fitSend();
}

function paintWallet() {
  const a = state.accounts[ACCOUNT];
  setText(walletTicker, state.ticker);
  if (!a) return;
  setText(cashEl, `${money(a.availableCash)} €`);
  const pos = a.positions?.[state.ticker] ?? 0;
  const av = a.availableShares?.[state.ticker] ?? pos;
  setText(posEl, av !== pos ? `${qty(pos)} (${qty(av)} libres)` : `${qty(pos)} tít.`);
}

/** Si la ficha cambia después de enviar, la clave ya usada se rota: otra orden no debe repetirla por accidente. */
function rotateKeyIfUsed() {
  if (lastSent && keyEl.value === lastSent.key) keyEl.value = newKey();
}
form.addEventListener('input', (e) => { if (e.target !== keyEl) rotateKeyIfUsed(); });
form.addEventListener('change', (e) => { if (e.target !== keyEl) rotateKeyIfUsed(); });

typeEl.addEventListener('change', syncType);
form.addEventListener('change', (e) => { if (e.target.name === 'side') { autoPrice(); syncAmount(); } });
priceEl.addEventListener('input', () => { priceAuto = priceEl.value.trim() === ''; syncAmount(); if (priceEl.getAttribute('aria-invalid')) validatePrice(); });
qtyEl.addEventListener('input', () => { syncAmount(); if (qtyEl.getAttribute('aria-invalid')) validateQty(); });
priceEl.addEventListener('blur', validatePrice);
qtyEl.addEventListener('blur', validateQty);

on('ticker', () => { priceAuto = true; rotateKeyIfUsed(); autoPrice(); paintWallet(); });
on('book', (t) => { if (t === state.ticker) { if (priceAuto && !priceEl.value) autoPrice(); syncAmount(); } });
on('accounts', paintWallet);

/* ── Validación (solo tras interactuar) ────────────────────────── */
function setErr(input, msg) {
  const p = document.getElementById(input.getAttribute('aria-describedby'));
  input.setAttribute('aria-invalid', 'true');
  p.textContent = msg; p.hidden = false;
}
function clearErr(input) {
  const p = document.getElementById(input.getAttribute('aria-describedby'));
  input.removeAttribute('aria-invalid');
  p.textContent = ''; p.hidden = true;
}
function validatePrice() {
  if (typeEl.value === 'MARKET') { clearErr(priceEl); return true; }
  if (!priceEl.value.trim()) { setErr(priceEl, 'Pon un precio: las órdenes limit lo necesitan.'); return false; }
  if (!normalizePrice(priceEl.value)) {
    const v = priceEl.value.trim();
    const thousands = /\d\.\d{3}(,|$)/.test(v) || (v.includes('.') && v.includes(','));
    setErr(priceEl, thousands
      ? 'Escribe el precio sin separador de miles: 1000,50 en lugar de 1.000,50.'
      : 'Usa un precio con 2 decimales como máximo, por ejemplo 100,05.');
    return false;
  }
  clearErr(priceEl); return true;
}
function validateQty() {
  const { error } = parseQty(qtyEl.value);
  if (error) { setErr(qtyEl, error); return false; }
  clearErr(qtyEl); return true;
}

/** Cuerpo de la orden, o null (con el error ya pintado) si la cantidad no es válida o pasa del tope. */
function readForm() {
  const { value: quantity, error } = parseQty(qtyEl.value);
  if (error) { setErr(qtyEl, error); qtyEl.focus(); return null; }
  const body = { accountId: ACCOUNT, ticker: state.ticker, side: side(), type: typeEl.value, quantity };
  if (typeEl.value !== 'MARKET') body.price = normalizePrice(priceEl.value);
  return body;
}

function fillForm(body, key) {
  form.elements.side.value = body.side;
  typeEl.value = body.type;
  qtyEl.value = String(body.quantity);
  if (body.price) { priceEl.value = money(body.price).replace(/\./g, ''); priceAuto = false; } else { priceEl.value = ''; }
  if (key) keyEl.value = key;
  clearErr(priceEl); clearErr(qtyEl);
  syncType();
}

/* ── Envío ─────────────────────────────────────────────────────── */
async function submit(body, key, { label } = {}) {
  busy = true;
  sendBtn.setAttribute('aria-busy', 'true');
  const requestId = uuid();
  try {
    const res = await api('api/orders', { method: 'POST', body, headers: { 'Idempotency-Key': key, 'X-Request-Id': requestId } });
    const replayed = res.headers.get('Idempotent-Replayed') === 'true';
    lastSent = { body, key };
    showOk(res, replayed, key, label);
    emit('order-result', { requestId: res.requestId, order: res.data.order, trades: res.data.trades, replayed });
    emit('my-order', { order: res.data.order, trades: res.data.trades, replayed, key });
    keyEl.value = newKey(); // la siguiente orden no debe repetir clave por accidente (tampoco tras una repetición)
    refreshAccounts();
    return { ok: true, res, replayed };
  } catch (err) {
    if (!(err instanceof ApiError)) throw err;
    lastSent = { body, key };
    showProblem(err, label);
    emit('order-result', { requestId: err.requestId, problem: { ...err.problem, status: err.status } });
    emit('my-problem', err);
    return { ok: false, err };
  } finally {
    busy = false;
    sendBtn.removeAttribute('aria-busy');
  }
}

form.addEventListener('submit', async (e) => {
  e.preventDefault();
  if (busy) return;
  const okP = validatePrice();
  const okQ = validateQty();
  if (!okP || !okQ) { (okP ? qtyEl : priceEl).focus(); return; }
  const body = readForm();
  if (!body) return;
  if (!keyEl.value.trim()) keyEl.value = newKey();
  await submit(body, keyEl.value.trim());
});

/* ── Presentación de resultados ────────────────────────────────── */
function avgPrice(trades) {
  const q = trades.reduce((a, t) => a + Number(t.quantity), 0);
  const n = trades.reduce((a, t) => a + Number(t.notional), 0);
  return q ? n / q : null;
}

function showOk(res, replayed, key, label) {
  const { order, trades } = res.data;
  const st = order.cancelReason ? (REASONS[order.cancelReason] || order.cancelReason) : (STATUS[order.status] || order.status);
  const head = h('div', { class: 'res__head' },
    h('span', { class: 'res__status' }, replayed ? 'HTTP 200 · Replayed' : `HTTP ${res.status} · Creada`),
    h('span', { class: 'res__title' }, `${order.id} · ${st}`));
  const lines = [];
  if (label) lines.push(h('p', { class: 'res__detail' }, label));
  if (trades.length) {
    const avg = avgPrice(trades);
    lines.push(h('p', { class: 'res__detail' }, `${trades.length} ${trades.length === 1 ? 'trade' : 'trades'} · ${qty(order.filled)} títulos a ${money(avg)} de media`));
  } else if (order.status === 'NEW') {
    lines.push(h('p', { class: 'res__detail' }, `Reposa en el libro: ${qty(order.remaining)} a ${money(order.limitPrice)}.`));
  }
  if (replayed) {
    lines.push(h('p', { class: 'res__detail' }, 'Misma clave, misma respuesta: el servidor no ha creado una orden nueva.'));
  }
  const meta = h('p', { class: 'res__meta' },
    replayed ? h('code', {}, 'Idempotent-Replayed: true') : null,
    h('span', {}, 'Idempotency-Key ', h('code', {}, key)));
  resultEl.replaceChildren(h('div', { class: `res ${replayed ? 'res--replay' : 'res--ok'}` }, head, ...lines, meta));
}

function showProblem(err, label) {
  const p = err.problem;
  const head = h('div', { class: 'res__head' },
    h('span', { class: 'res__status' }, err.status ? `HTTP ${err.status}` : 'Sin red'),
    h('span', { class: 'res__title' }, p.title || 'Error'));
  const ridId = `rid-${err.requestId}`;
  const meta = h('div', { class: 'res__meta' },
    p.code ? h('code', {}, p.code) : null,
    err.requestId ? h('span', { class: 'copy' },
      'requestId ', h('code', { id: ridId }, err.requestId),
      h('button', { type: 'button', 'aria-label': 'Copiar requestId', onclick: (e) => copy(e.currentTarget, err.requestId) }, 'Copiar'),
      h('span', { class: 'copy__tip', role: 'status' })) : null);
  resultEl.replaceChildren(h('div', { class: 'res res--err' },
    head,
    // Una sola explicación: el detalle real del servidor (con cifras en es-ES). La etiqueta del preset solo si no hay detalle.
    p.detail ? h('p', { class: 'res__detail' }, humanDetail(p)) : (label ? h('p', { class: 'res__detail' }, label) : null),
    meta));
}

/** Pasa a es-ES las cifras y fechas del detalle del backend (que llegan en formato técnico). */
export function esDetail(text) {
  let t = String(text || '');
  t = t.replace(/\b\d{4}-\d{2}-\d{2}T[\d:.]+Z\b/g, (iso) => `las ${hms(parseIso(iso))}`);
  t = t.replace(/\b(\d+)\.(\d+)\b/g, (m, i, d) => (d.length === 2 ? money(m) : `${i},${d}`));
  t = t.trim();
  return /[.!?)]$/.test(t) ? t : `${t}.`;
}

function humanDetail(p) {
  const d = esDetail(p.detail);
  if (p.code === 'MARKET_HALTED') return `${d} Espera a que acabe la cuenta atrás del halt.`;
  return d;
}

const copyTimers = new WeakMap();
async function copy(btn, text) {
  const tip = btn.nextElementSibling;
  clearTimeout(copyTimers.get(btn));
  let ok = true;
  try { await navigator.clipboard.writeText(text); } catch { ok = false; }
  btn.toggleAttribute('data-copied', ok);
  tip.textContent = '';
  requestAnimationFrame(() => { tip.textContent = ok ? 'Copiado' : 'No se pudo copiar'; });
  copyTimers.set(btn, setTimeout(() => { btn.removeAttribute('data-copied'); tip.textContent = ''; }, 2000));
}

/* ── Presets ───────────────────────────────────────────────────── */
function emptyBook() {
  resultEl.replaceChildren(h('div', { class: 'res res--err' },
    h('div', { class: 'res__head' }, h('span', { class: 'res__status' }, 'Sin libro'), h('span', { class: 'res__title' }, 'No hay liquidez que usar')),
    h('p', { class: 'res__detail' }, 'El libro está vacío. Activa los market makers o restaura la demo y vuelve a probar.')));
}

/** Libro recién pedido con profundidad 50: las cantidades de los presets salen de la profundidad real de este instante. */
async function freshBook() {
  let b;
  try { b = await fetchDeepBook(state.ticker); } catch { b = state.books[state.ticker]; }
  if (!b || (!b.asks.length && !b.bids.length)) { emptyBook(); return null; }
  return b;
}

const PRESETS = {
  async limit() {
    const b = await freshBook(); if (!b) return;
    const px = b.bids[0]?.price || b.lastPrice;
    const body = { accountId: ACCOUNT, ticker: state.ticker, side: 'BUY', type: 'LIMIT', quantity: 10, price: px };
    fillForm(body, newKey());
    await submit(body, keyEl.value, { label: `Compra 10 al mejor bid (${money(px)}): se queda en el libro esperando contrapartida.` });
  },
  async sweep() {
    const b = await freshBook(); if (!b) return;
    const three = b.asks.slice(0, 3);
    const q = three.reduce((a, l) => a + Number(l.quantity), 0);
    if (!q) { emptyBook(); return; }
    const body = { accountId: ACCOUNT, ticker: state.ticker, side: 'BUY', type: 'MARKET', quantity: q };
    fillForm(body, newKey());
    await submit(body, keyEl.value, { label: `Market de ${qty(q)} = suma de los 3 primeros asks (${three.map((l) => `${qty(l.quantity)} a ${money(l.price)}`).join(', ')}).` });
  },
  async fat() {
    const b = state.books[state.ticker];
    const ref = b?.lastPrice || b?.asks[0]?.price;
    if (!ref) { emptyBook(); return; }
    const px = fromCents(Math.round(toCents(ref) * 1.2));
    const body = { accountId: ACCOUNT, ticker: state.ticker, side: 'BUY', type: 'LIMIT', quantity: 1, price: px };
    fillForm(body, newKey());
    await submit(body, keyEl.value, { label: `Limit a ${money(px)}, un 20 % por encima del último (${money(ref)}).` });
  },
  async fok() {
    const b = await freshBook(); if (!b) return;
    const depth = b.asks.reduce((a, l) => a + Number(l.quantity), 0);
    if (!depth) { emptyBook(); return; }
    const ref = b.lastPrice || b.asks[0].price;
    // El doble de toda la profundidad de asks: aunque entre liquidez entre la foto y la orden, no llega.
    // Precio a +4 % para quedar dentro del fat-finger (5 %): el motivo es la liquidez, no el riesgo.
    const px = fromCents(Math.round(toCents(ref) * 1.04));
    const q = depth * 2;
    const body = { accountId: ACCOUNT, ticker: state.ticker, side: 'BUY', type: 'FOK', quantity: q, price: px };
    fillForm(body, newKey());
    await submit(body, keyEl.value, { label: `FOK de ${qty(q)}: el doble de toda la profundidad de asks (${qty(depth)}). O casa entera o nada.` });
  },
  async replay() {
    if (!lastSent) {
      await PRESETS.limit();
      if (!lastSent) return;
    }
    const { body, key } = lastSent;
    fillForm(body, key);
    // La clave repetida es justo lo que este preset enseña: se despliegan las opciones avanzadas para verla.
    document.getElementById('adv').open = true;
    await submit(body, key, { label: `Reenvío idéntico con la clave ${key}.` });
  },
};

function paintPresets() {
  const order = ['limit', 'sweep', 'fat', 'fok', 'replay'];
  const next = order.find((k) => !done.has(k));
  for (const b of presetBtns) {
    const k = b.dataset.preset;
    b.classList.toggle('is-next', k === next);
    b.classList.toggle('is-done', done.has(k));
  }
}

for (const b of presetBtns) {
  b.addEventListener('click', async () => {
    if (busy) return;
    b.setAttribute('aria-busy', 'true');
    try { await PRESETS[b.dataset.preset](); } finally { b.removeAttribute('aria-busy'); }
    done.add(b.dataset.preset);
    paintPresets();
  });
}

on('reset', () => {
  lastSent = null;
  priceAuto = true;
  done.clear();
  paintPresets();
  resultEl.replaceChildren(h('p', { class: 'result__empty' }, 'Demo restaurada. Pulsa un preset o envía la ficha: aquí verás la respuesta real de la API.'));
  keyEl.value = newKey();
  autoPrice();
});

syncType();
paintPresets();
paintWallet();
