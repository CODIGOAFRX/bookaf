// Barra superior: botones de ticker, fase del mercado, conexión, market makers, integridad y adaptador.
import { state, on, emit, h, setText, announce, serverNow } from './core.js';
import { money, countdown, hms } from './format.js';
import { integrityDelta } from './ledger.js';

const group = document.getElementById('tickers');
let buttons = [];

/** Pinta un botón por ticker de /api/tickers (aria-pressed: no son pestañas, no tienen panel propio). */
function buildTickers() {
  buttons = state.tickers.map((t) => h('button', { type: 'button', class: 'tk', 'data-ticker': t, 'aria-pressed': String(t === state.ticker) },
    h('span', { class: 'plate tk__sym', translate: 'no' }, t),
    h('span', { class: 'tk__price n', 'data-price': '' }, '—'),
    h('span', { class: 'halt', 'data-halt': '', hidden: true })));
  group.replaceChildren(...buttons);
  state.tickers.forEach(paintTab);
}

export function selectTicker(ticker) {
  if (!state.tickers.includes(ticker) || state.ticker === ticker) return;
  state.ticker = ticker;
  for (const b of buttons) b.setAttribute('aria-pressed', String(b.dataset.ticker === ticker));
  emit('ticker', ticker);
  paintPhase();
}

group.addEventListener('click', (e) => {
  const b = e.target.closest('[data-ticker]');
  if (b) selectTicker(b.dataset.ticker);
});

function paintTab(ticker) {
  const tab = buttons.find((t) => t.dataset.ticker === ticker);
  if (!tab) return;
  const b = state.books[ticker];
  setText(tab.querySelector('[data-price]'), b?.lastPrice ? money(b.lastPrice) : '—');
  const plate = tab.querySelector('[data-halt]');
  const until = state.haltedUntil[ticker];
  plate.hidden = !until;
  if (until) setText(plate, `HALTED · ${countdown(until - serverNow())}`);
}

/* Fase del mercado del ticker seleccionado, siempre visible. */
const phase = document.getElementById('phase');
function paintPhase() {
  const t = state.ticker;
  const until = state.haltedUntil[t];
  // La placa HALTED con su cuenta atrás va en el botón del ticker; aquí solo el resumen global, sin placa.
  const halted = Object.keys(state.haltedUntil).length;
  phase.dataset.state = halted ? 'halted' : state.books[t] ? 'open' : 'unknown';
  setText(phase.querySelector('[data-text]'), halted
    ? `${halted} ${halted === 1 ? 'valor detenido' : 'valores detenidos'}`
    : state.books[t] ? 'Continua · OPEN' : 'Fase: sin datos');
  phase.title = halted
    ? `Detenidos: ${Object.keys(state.haltedUntil).join(', ')}${until ? ` (${t} reabre en ${countdown(until - serverNow())})` : ''}`
    : 'Sesión continua: todos los valores negocian';
}

on('tickers', buildTickers);
on('book', (t) => { paintTab(t); if (t === state.ticker) paintPhase(); });
on('halt', (t) => {
  paintTab(t);
  paintPhase();
  // Si el halt lo ha provocado el caos de esta pestaña, ya lo anuncia la tarjeta del caos: un solo anuncio.
  if (Date.now() - (state.ownChaosAt || 0) < 4000) return;
  announce(state.haltedUntil[t] ? `${t} detenido por la banda de volatilidad.` : `${t} vuelve a negociar.`);
});
on('tick', () => { for (const t of state.tickers) paintTab(t); paintPhase(); });

/* Conexión SSE y estado sin conexión */
const conn = document.getElementById('conn');
const CONN_TEXT = {
  connecting: 'Conectando…',
  live: 'En directo',
  reconnecting: 'Reconectando…',
  down: 'Sin conexión · reintentando',
};
const staleEls = [document.getElementById('book-stale'), document.getElementById('corro-stale')];
on('conn', (s) => {
  conn.dataset.state = s;
  setText(conn.querySelector('[data-text]'), CONN_TEXT[s] || s);
  const offline = s === 'reconnecting' || s === 'down';
  document.body.classList.toggle('is-offline', offline);
  for (const el of staleEls) {
    el.hidden = !offline;
    // Sin «·» final: la placa ya se separa del texto vecino por margen y, en el corro, va sola.
    if (offline) setText(el, state.lastLiveAt ? `datos de las ${hms(state.lastLiveAt)}` : 'sin datos');
  }
  if (offline) { state.mmEnabled = null; paintMm(); }
  if (s === 'reconnecting' || s === 'down') announce('Conexión en directo perdida. Reconectando.');
  if (s === 'live' && conn.dataset.was === 'offline') announce('Conexión en directo restablecida.');
  conn.dataset.was = offline ? 'offline' : 'live';
});

/* Market makers */
const mm = document.getElementById('mm-status');
function paintMm() {
  const makers = Object.values(state.accounts).filter((a) => a.marketMaker).length;
  let text = 'Market makers: sin datos';
  let st = 'unknown';
  if (state.mmEnabled === true) { text = `MM ×${makers || '?'}`; st = 'on'; }
  if (state.mmEnabled === false) { text = 'MM en pausa'; st = 'off'; }
  if (state.mmEnabled === null) text = 'MM sin datos';
  mm.dataset.state = st;
  setText(mm.querySelector('[data-text]'), text);
  mm.title = st === 'on' ? `${makers} market makers activos (MM-1 y MM-2), recotizando cada ~400 ms`
    : st === 'off' ? 'Market makers en pausa' : 'Market makers: sin datos';
}
on('mm', paintMm);
on('accounts', paintMm);

/* Placa de integridad */
const pill = document.getElementById('integrity-pill');
on('integrity', (data) => {
  const { eur, allZero } = integrityDelta(data);
  const ok = data.ok && allZero;
  pill.dataset.state = ok ? 'ok' : 'fail';
  setText(pill.querySelector('[data-expr]'), `ΣD − ΣC = ${money(eur)}`);
  pill.setAttribute('aria-label', ok
    ? `Ledger cuadrado: suma de débitos menos suma de créditos igual a ${money(eur)}. Abre el auditor.`
    : 'Fallo de integridad en el ledger. Abre el auditor.');
});
pill.addEventListener('click', () => emit('open-tab', 'ledger'));

/* Adaptador activo */
on('system', (s) => {
  const el = document.querySelector('[data-adapter]');
  setText(el, s.persistence === 'memoria' ? 'memory' : s.persistence === 'postgresql' ? 'postgres' : s.profile);
  document.getElementById('adapter-tag').title = `Perfil ${s.profile} · persistencia ${s.persistence} · versión ${s.version}`;
});

document.getElementById('link-como').addEventListener('click', (e) => {
  e.preventDefault();
  emit('open-tab', 'como');
});

buildTickers();
