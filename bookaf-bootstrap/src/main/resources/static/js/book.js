// Libro de órdenes: escalera de asks arriba y bids abajo, con profundidad en escala fija.
import { state, on, h, setText, rafBatch, JACKETS, serverNow } from './core.js';
import { money, qty, pct, signed, clock, countdown, priceKey } from './format.js';
import { levelAccounts } from './market.js';

const ROWS = 8;            // huecos fijos por lado: el layout no salta aunque cambie la profundidad
const FULL_SCALE = 100;    // escala fija: barra llena = 100 títulos (no depende del máximo visible)

const section = document.getElementById('libro');
const bookEl = document.getElementById('book');
const asksBody = document.getElementById('asks');
const bidsBody = document.getElementById('bids');
const pxEl = document.getElementById('last-px');
const chgEl = document.getElementById('last-chg');
const whenEl = document.getElementById('last-when');
const haltEl = document.getElementById('book-halt');
const noteEl = document.getElementById('book-note');
const spreadEl = document.querySelector('#spread [data-spread]');
const midEl = document.querySelector('#spread [data-mid]');
const titleTicker = document.querySelector('[data-book-ticker]');

function makeRow() {
  const bar = h('span', { class: 'lv__bar', 'aria-hidden': 'true' });
  const px = h('span', { class: 'lv__px' }, '—');
  const swatches = h('span', { class: 'lv__jks', 'aria-hidden': 'true' });
  const who = h('span', {}, 'sin nivel');
  const tr = h('tr', { class: 'lv is-empty' },
    h('td', {}, bar, px),
    h('td', {}),
    h('td', {}, h('span', { class: 'lv__acct' }, swatches, who)));
  tr._ = { bar, px, qty: tr.children[1], swatches, who, price: null, key: '' };
  return tr;
}

const askRows = Array.from({ length: ROWS }, makeRow);
const bidRows = Array.from({ length: ROWS }, makeRow);
asksBody.append(...askRows);
bidsBody.append(...bidRows);

/** Chaquetas planas, una por cuenta, sin rehacer el DOM si no cambian. */
function paintJackets(r, accounts) {
  const key = accounts.join(',');
  if (r.key === key) return;
  r.key = key;
  r.swatches.replaceChildren(...accounts.map((a) => h('span', { class: 'jk', style: `--jk: ${JACKETS[a] || 'var(--j-mixto)'}` })));
}

function paintRow(tr, level, side, ticker, best) {
  const r = tr._;
  if (!level) {
    if (!tr.classList.contains('is-empty')) {
      tr.className = 'lv is-empty';
      setText(r.px, '—'); setText(r.qty, ''); setText(r.who, 'sin nivel');
      r.bar.style.setProperty('--w', 0);
      r.swatches.replaceChildren(); r.key = '';
      r.price = null;
      tr.title = 'Peldaño vacío: no hay órdenes a este nivel';
    }
    return;
  }
  const q = Number(level.quantity);
  r.price = priceKey(level.price);
  tr.classList.remove('is-empty');
  tr.classList.toggle('is-best', best);
  tr.classList.toggle('is-over', q > FULL_SCALE);
  setText(r.px, money(level.price));
  setText(r.qty, qty(q));
  r.bar.style.setProperty('--w', Math.min(q / FULL_SCALE, 1).toFixed(3));

  const { accounts, complete, knownOrders } = levelAccounts(ticker, side, level.price, q);
  const n = `${level.orders} ${level.orders === 1 ? 'orden' : 'órdenes'}`;
  let label;
  if (complete && accounts.length) {
    paintJackets(r, accounts);
    label = accounts.length <= 2 ? accounts.join(' + ') : `${accounts.length} cuentas`;
  } else {
    // Órdenes anteriores a la carga de la página: no se sabe de quién son, así que no se inventa chaqueta.
    paintJackets(r, accounts);
    const unknown = Math.max(1, level.orders - knownOrders);
    label = accounts.length ? `${accounts.join(' + ')} +${unknown} ${unknown === 1 ? 'orden' : 'órdenes'}` : n;
  }
  setText(r.who, label);
  tr.title = `${side === 'SELL' ? 'Venta' : 'Compra'} ${qty(q)} a ${money(level.price)} · ${n}${complete && accounts.length ? ` · ${accounts.join(', ')}` : ' · cuentas no conocidas del todo'}`;
}

function render() {
  const t = state.ticker;
  const b = state.books[t];
  setText(titleTicker, t);
  if (!b) { bookEl.dataset.state = 'loading'; return; }
  bookEl.dataset.state = 'ready';

  // Asks: el mejor (más barato) pegado al spread, así que se pintan de abajo arriba.
  const asks = b.asks.slice(0, ROWS);
  // Con menos de ROWS niveles, los huecos vacíos quedan arriba (lejos del spread).
  for (let i = 0; i < ROWS; i++) {
    const idx = ROWS - 1 - i; // fila i muestra el nivel idx empezando por el peor
    paintRow(askRows[i], asks[idx], 'SELL', t, idx === 0);
  }
  const bids = b.bids.slice(0, ROWS);
  for (let i = 0; i < ROWS; i++) paintRow(bidRows[i], bids[i], 'BUY', t, i === 0);
  // Las barras arrancan donde acaba el precio más largo visible (en ch de la fuente mono): nunca lo pisan.
  const pxChars = Math.max(6, ...asks.map((l) => money(l.price).length), ...bids.map((l) => money(l.price).length));
  bookEl.style.setProperty('--px-ch', pxChars);
  // Con precios de más de 9 caracteres («99.999,99») no queda sitio al lado: la barra baja a una franja fina.
  bookEl.toggleAttribute('data-px-largo', pxChars > 9);

  // Último precio y variación respecto al último distinto. Sin un trade conocido en esta sesión (recién
  // reconectado o tras un reset) no hay variación que enseñar: se calcularía contra un precio de otra vida.
  setText(pxEl, b.lastPrice ? money(b.lastPrice) : '—');
  // El precio grande se ajusta a la columna según sus caracteres (mínimo 6, para que no salte con cada tick).
  pxEl.style.setProperty('--chars', Math.max(6, pxEl.textContent.length));
  const prev = state.prevLast[t];
  if (b.lastPrice && prev && state.lastTradeAt[t]) {
    const d = Number(b.lastPrice) - Number(prev);
    setText(chgEl, `${signed(d)} (${pct((d / Number(prev)) * 100)})`);
    chgEl.title = `Respecto al precio anterior, ${money(prev)}`;
  } else {
    setText(chgEl, '');
    chgEl.title = '';
  }
  const lt = state.lastTradeAt[t];
  setText(whenEl, lt ? `último trade · ${clock(lt)}` : 'sin trades todavía');

  // Spread y medio.
  const ba = b.asks[0] ? Number(b.asks[0].price) : null;
  const bb = b.bids[0] ? Number(b.bids[0].price) : null;
  if (ba !== null && bb !== null) {
    const spread = ba - bb;
    const mid = (ba + bb) / 2;
    setText(spreadEl, `${money(spread)} · ${pct((spread / mid) * 100).replace('+', '')}`);
    setText(midEl, money(mid));
  } else {
    setText(spreadEl, '—');
    setText(midEl, '—');
  }

  paintHalt();

  if (!b.asks.length && !b.bids.length && !state.haltedUntil[t]) {
    noteEl.hidden = false;
    setText(noteEl, 'Libro vacío: no hay órdenes vivas. Si pausaste los market makers, vuelve a activarlos en el panel de caos.');
  } else if (!state.haltedUntil[t]) {
    noteEl.hidden = true;
  }
}

function paintHalt() {
  const t = state.ticker;
  const until = state.haltedUntil[t];
  section.classList.toggle('is-halted', !!until);
  if (until) {
    const left = countdown(until - serverNow());
    haltEl.hidden = false;
    setText(haltEl, `HALTED · ${left}`);
    noteEl.hidden = false;
    const info = state.haltInfo[t];
    const why = info?.triggerPrice && info?.referencePrice
      ? `La banda LULD detuvo una ejecución a ${money(info.triggerPrice)}, fuera de ±10 % sobre ${money(info.referencePrice)}.`
      : 'Negociación detenida por la banda LULD.';
    setText(noteEl, `${why} Las órdenes nuevas reciben 409 MARKET_HALTED. Reabre en ${left}.`);
  } else {
    haltEl.hidden = true;
  }
}

const schedule = rafBatch(render);
on('book', (t) => { if (t === state.ticker) schedule(); });
on('halt', (t) => { if (t === state.ticker) schedule(); });
on('tick', () => { if (state.haltedUntil[state.ticker] || !haltEl.hidden) paintHalt(); });
on('ticker', () => render());

/* Destello del nivel que casa: teal de la tarjeta en dos pasos de 180 ms y fuera, sin fundido (el compás de la perforadora).
   Como mucho uno por fila cada 400 ms: nunca más de tres destellos por segundo. */
const lastFlash = new WeakMap();
function flash(el) {
  const now = performance.now();
  if (now - (lastFlash.get(el) || 0) < 400) return;
  lastFlash.set(el, now);
  el.animate(
    [{ backgroundColor: 'rgb(10 169 155 / 0.9)' }, { backgroundColor: 'rgb(10 169 155 / 0)' }],
    { duration: 360, easing: 'steps(2, end)' },
  );
}

on('trade', (p) => {
  if (p.ticker !== state.ticker) return;
  const key = priceKey(p.price);
  const row = [...askRows, ...bidRows].find((r) => r._.price === key);
  flash(row || pxEl.parentElement);
  if (row) flash(pxEl.parentElement);
});

render();
