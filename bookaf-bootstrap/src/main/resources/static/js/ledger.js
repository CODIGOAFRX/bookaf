// Ledger · auditor: últimos asientos con sus apuntes y el panel de integridad.
import { state, on, api, h, setText, throttle, jacket } from './core.js';
import { money, qty, clock, parseIso, toCents } from './format.js';

/** «BKAF 15 @ 100.35» → «BKAF 15 @ 100,35». */
const esNums = (t) => String(t || '').replace(/(\d+)\.(\d{2})(?!\d)/g, (m) => money(m));

const body = document.getElementById('ledger-body');
const onlyEl = document.getElementById('ledger-only');
const metaEl = document.getElementById('ledger-meta');
const tickerLbl = document.querySelector('[data-ledger-ticker]');
const integ = document.getElementById('integ');

let entries = [];
let lastFetch = 0;
const seen = new Set();

export const getEntries = () => entries;

/** ΣD − ΣC por activo, en céntimos/unidades enteras (sin flotantes). */
export function integrityDelta(data) {
  const assets = new Set([...Object.keys(data.totalDebits || {}), ...Object.keys(data.totalCredits || {})]);
  let allZero = true;
  let eur = 0;
  for (const a of assets) {
    const d = toCents(data.totalDebits?.[a] ?? '0');
    const c = toCents(data.totalCredits?.[a] ?? '0');
    const diff = (Number.isFinite(d) ? d : 0) - (Number.isFinite(c) ? c : 0);
    if (diff !== 0) allZero = false;
    if (a === 'EUR') eur = diff / 100;
  }
  return { eur, allZero };
}

const KIND = { CASH: 'Efectivo', SECURITIES: 'Títulos', FEES: 'Comisiones', EQUITY: 'Capital de siembra' };
const ENTRY = { DEPOSIT: 'Depósito', TRADE: 'Liquidación', FEE: 'Comisión', ADJUSTMENT: 'Ajuste' };

function amount(p) {
  return p.asset === 'EUR' ? money(p.amount) : `${qty(p.amount)} tít.`;
}

function relevant(e) {
  if (!onlyEl.checked) return true;
  return e.postings.some((p) => p.asset === state.ticker) || (e.description || '').includes(state.ticker);
}

function render() {
  setText(tickerLbl, state.ticker);
  const list = entries.filter(relevant).slice(0, 25);
  if (!entries.length) {
    body.replaceChildren(h('tr', {}, h('td', { colspan: 6, class: 'empty' }, 'Todavía no hay asientos.')));
    return;
  }
  if (!list.length) {
    body.replaceChildren(h('tr', {}, h('td', { colspan: 6, class: 'empty' }, `Ningún asiento reciente toca ${state.ticker}. Lanza un preset o quita el filtro.`)));
    return;
  }
  const frag = document.createDocumentFragment();
  for (const e of list) {
    const fresh = !seen.has(e.id) && seen.size > 0;
    const head = h('tr', { class: `entry${fresh ? ' is-new' : ''}` },
      h('th', { colspan: 6, scope: 'rowgroup' },
        h('b', {}, e.id), ` · nº ${e.sequence} · `, h('span', { class: 'stamp' }, clock(parseIso(e.postedAt))), ` · ${(e.description || '').toLowerCase().startsWith((ENTRY[e.kind] || e.kind).toLowerCase()) ? esNums(e.description) : `${ENTRY[e.kind] || e.kind}: ${esNums(e.description)}`}`,
        ` · hash ${e.hash.slice(0, 8)}…`));
    frag.append(head);
    e.postings.forEach((p, i) => {
      const debit = p.direction === 'DEBIT';
      frag.append(h('tr', { class: fresh ? 'is-new' : '' },
        h('td', { class: 'seq' }, `${e.id}·${i + 1}`),
        h('td', {}, h('span', { class: 'acc' }, jacket(p.owner), p.owner)),
        h('td', {}, `${KIND[p.kind] || p.kind}${p.asset !== 'EUR' ? ` ${p.asset}` : ''}`),
        h('td', { class: debit ? 'num' : 'num dash' }, debit ? amount(p) : '—'),
        h('td', { class: debit ? 'num dash' : 'num' }, debit ? '—' : amount(p)),
        // Columna única con signo para pantallas estrechas (débito +, crédito −); en escritorio se oculta.
        h('td', { class: 'num amt' }, `${debit ? '+' : '−'}${amount(p)}`)));
    });
  }
  for (const e of entries) seen.add(e.id);
  body.replaceChildren(frag);
  setText(metaEl, `actualizado ${clock(lastFetch)}`);
}

async function load() {
  try {
    const { data } = await api('api/ledger/entries?limit=50');
    entries = data;
    lastFetch = Date.now();
    render();
  } catch {
    if (!entries.length) body.replaceChildren(h('tr', {}, h('td', { colspan: 6, class: 'empty' }, 'No se pudo cargar el ledger. Se reintenta con el siguiente asiento.')));
  }
}

const throttledLoad = throttle(load, 1200);

on('sse:ledger.posted', throttledLoad);
on('reset', () => { seen.clear(); load(); });
on('resync', load);
on('ticker', render);
onlyEl.addEventListener('change', render);

/* Panel de integridad */
on('integrity', (d) => {
  const { allZero } = integrityDelta(d);
  const ok = d.ok && d.balanced && d.chainIntact && allZero;
  integ.dataset.state = ok ? 'ok' : 'fail';
  setText(integ.querySelector('[data-entries]'), qty(d.entries));
  setText(integ.querySelector('[data-deb]'), money(d.totalDebits?.EUR ?? 0));
  setText(integ.querySelector('[data-cred]'), money(d.totalCredits?.EUR ?? 0));
  const delta = (toCents(d.totalDebits?.EUR ?? '0') - toCents(d.totalCredits?.EUR ?? '0')) / 100;
  setText(integ.querySelector('[data-delta]'), money(delta));
  const titles = Object.keys(d.totalDebits || {}).filter((a) => a !== 'EUR');
  setText(integ.querySelector('[data-sub]'),
    `Importes en EUR. Títulos (${titles.join(', ')}) también cuadran por separado. Cadena de hash ${d.chainIntact ? 'íntegra' : `rota en el asiento ${d.firstBrokenSequence}`}.`);
  setText(integ.querySelector('[data-ver]'), ok ? `Integridad verificada · ${clock(Date.now()).slice(0, 8)}` : `Fallo de integridad${d.firstBrokenSequence ? ` · asiento ${d.firstBrokenSequence}` : ''}`);
});

on('integrity-error', () => {
  if (integ.dataset.state === 'loading') setText(integ.querySelector('[data-ver]'), 'No se pudo comprobar · reintentando');
});

load();
