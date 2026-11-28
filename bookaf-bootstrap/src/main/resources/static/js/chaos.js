// Panel de caos: flash crash, ráfaga, pausa de market makers y restaurar demo.
import { state, on, emit, api, ApiError, h, setText, announce, serverNow } from './core.js';
import { money, qty, clock, parseIso, countdown } from './format.js';
import { esDetail } from './ticket.js';
import { loadAll } from './market.js';

const out = document.getElementById('chaos-out');
const mmBtn = document.getElementById('mm-toggle');
const resetBtn = document.getElementById('reset-btn');

function card(title, rows, note) {
  return h('div', { class: 'co' },
    h('div', { class: 'co__h' }, h('b', {}, title), h('small', { class: 'n' }, clock(Date.now()))),
    rows.length ? h('dl', {}, ...rows.flatMap(([k, v]) => [h('dt', {}, k), h('dd', {}, v)])) : null,
    note ? h('p', {}, note) : null);
}

function fail(title, err) {
  const p = err instanceof ApiError ? err.problem : {};
  const msg = `${p.title || 'Error'}${p.detail ? `: ${esDetail(p.detail)}` : ''}${p.code ? ` (${p.code})` : ''}`;
  out.replaceChildren(card(title, [], msg));
  announce(`${title}: ${msg}`);
}

/* Cuenta atrás viva del halt dentro de la tarjeta (en móvil el libro queda fuera de la vista). */
let live = null; // { ticker, until, el, why }
function paintLive() {
  if (!live || !live.el.isConnected) { live = null; return; }
  const until = state.haltedUntil[live.ticker] || live.until;
  const left = until - serverNow();
  setText(live.el, left > 0 ? `${clock(until).slice(0, 8)} · quedan ${countdown(left)}` : `${clock(until).slice(0, 8)} · ya reabierto`);
  const info = state.haltInfo[live.ticker];
  if (live.why && info?.triggerPrice && info?.referencePrice) {
    setText(live.why, `La banda LULD detuvo una ejecución a ${money(info.triggerPrice)}, fuera de ±10 % sobre ${money(info.referencePrice)}.`);
  }
}
on('tick', paintLive);
on('halt', paintLive);

async function run(btn, fn) {
  if (btn.getAttribute('aria-busy') === 'true') return;
  btn.setAttribute('aria-busy', 'true');
  try { await fn(); } finally { btn.removeAttribute('aria-busy'); }
}

async function crash(btn) {
  const ticker = state.ticker;
  await run(btn, async () => {
    try {
      state.ownChaosAt = Date.now();
      const { data } = await api('api/chaos/flash-crash', { method: 'POST', body: { ticker, percent: 0.12 } });
      const until = data.haltedUntil ? parseIso(data.haltedUntil) : null;
      const untilEl = h('span', {}, until ? clock(until).slice(0, 8) : 'sin halt');
      const why = h('p', { class: 'co__why' });
      out.replaceChildren(card(`Flash crash · ${ticker}`, [
        ['Objetivo (−12 %)', money(data.targetPrice)],
        ['Último alcanzado', money(data.lastPrice)],
        ['Halt hasta', untilEl],
        ['Órdenes · trades', `${qty(data.ordersSubmitted)} · ${qty(data.trades)}`],
      ], esDetail(data.detail)));
      out.firstElementChild.append(why);
      if (until) { live = { ticker, until, el: untilEl, why }; paintLive(); }
      announce(data.haltTriggered
        ? `Flash crash en ${ticker}: último precio ${money(data.lastPrice)}; la banda LULD detiene el valor hasta las ${clock(until).slice(0, 8)}.`
        : `Flash crash en ${ticker} aplicado sin halt; último precio ${money(data.lastPrice)}.`);
    } catch (err) { fail(`Flash crash · ${ticker}`, err); }
  });
}

async function burst(btn) {
  const ticker = state.ticker;
  await run(btn, async () => {
    try {
      state.ownChaosAt = Date.now();
      const { data } = await api('api/chaos/burst', { method: 'POST', body: { ticker, count: 50 } });
      out.replaceChildren(card(`Ráfaga · ${ticker}`, [
        ['Enviadas', qty(data.ordersSubmitted)],
        ['Rechazadas por riesgo', qty(data.ordersRejected)],
        ['Trades', qty(data.trades)],
        ['Halt', data.haltTriggered ? 'sí' : 'no'],
      ], esDetail(data.detail)));
      announce(`Ráfaga de ${data.ordersSubmitted} órdenes en ${ticker}: ${data.trades} trades.`);
    } catch (err) { fail(`Ráfaga · ${ticker}`, err); }
  });
}

async function toggleMm(btn) {
  await run(btn, async () => {
    const enable = state.mmEnabled === false;
    try {
      const { data } = await api('api/chaos/market-makers', { method: 'POST', body: { enabled: enable } });
      state.mmEnabled = !!data.enabled;
      emit('mm');
      out.replaceChildren(card('Market makers', [['Estado', data.enabled ? 'activos' : 'en pausa']],
        data.enabled ? 'Vuelven a cotizar cada ~400 ms.' : 'Dejan de recotizar: el libro se queda con lo que haya. Sin liquidez, las market se cancelan.'));
      announce(data.enabled ? 'Market makers activos.' : 'Market makers en pausa.');
    } catch (err) { fail('Market makers', err); }
  });
}

/* Restaurar es destructivo y compartido: pide un segundo clic (no modal, sin mover nada). */
let armTimer = null;
let armedAt = 0;
function disarm() {
  clearTimeout(armTimer);
  resetBtn.classList.remove('is-armed');
  setText(resetBtn, 'Restaurar demo');
}

async function reset(btn) {
  if (!btn.classList.contains('is-armed')) {
    btn.classList.add('is-armed');
    armedAt = performance.now();
    setText(btn, 'Confirmar: borra el estado de todos');
    announce('Pulsa otra vez para restaurar la demo. Se borran órdenes, trades y asientos de todas las sesiones.');
    armTimer = setTimeout(disarm, 5000);
    return;
  }
  if (performance.now() - armedAt < 400) return; // un doble clic no confirma
  disarm();
  await run(btn, async () => {
    try {
      await api('api/demo/reset', { method: 'POST' });
      out.replaceChildren(card('Demo restaurada', [], 'Cuentas resembradas, libros con su apertura, ledger desde el asiento 1.'));
      announce('Demo restaurada.');
      loadAll();
    } catch (err) { fail('Restaurar demo', err); }
  });
}

resetBtn.addEventListener('blur', () => { if (resetBtn.classList.contains('is-armed')) disarm(); });

document.querySelector('.chaos__grid').addEventListener('click', (e) => {
  const btn = e.target.closest('[data-chaos]');
  if (!btn) return;
  ({ crash, burst, mm: toggleMm, reset })[btn.dataset.chaos](btn);
});

function paintMm() {
  setText(mmBtn, state.mmEnabled === false ? 'Activar market makers' : 'Pausar market makers');
}
on('mm', paintMm);

/* Si otra sesión aplica caos, también se ve aquí. */
on('sse:chaos.applied', ({ payload: p }) => {
  if (out.childElementCount) return;
  out.replaceChildren(card(p.action === 'flash-crash' ? `Flash crash · ${p.ticker} (otra sesión)` : `Ráfaga · ${p.ticker} (otra sesión)`, [
    ['Trades', qty(p.trades)], ['Halt', p.haltTriggered ? 'sí' : 'no'],
  ], p.detail));
});

