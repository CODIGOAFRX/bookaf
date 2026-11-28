// Formato de cifras y horas en es-ES. Solo para mostrar: la aritmética de dinero la hace el backend
// (la estimación del botón Enviar se calcula en céntimos BigInt, sin flotantes).

const grouping = (() => {
  try { new Intl.NumberFormat('es-ES', { useGrouping: 'always' }); return 'always'; } catch { return true; }
})();

const fmt2 = new Intl.NumberFormat('es-ES', { minimumFractionDigits: 2, maximumFractionDigits: 2, useGrouping: grouping });
const fmt3 = new Intl.NumberFormat('es-ES', { minimumFractionDigits: 3, maximumFractionDigits: 3, useGrouping: grouping });
const fmt0 = new Intl.NumberFormat('es-ES', { maximumFractionDigits: 0, useGrouping: grouping });

const DECIMAL = /^-?\d+(\.\d+)?$/;

/**
 * Precio o importe (string decimal, BigInt o número) → «4.002,00». Los strings decimales se pasan tal cual a
 * Intl, que los formatea como decimales exactos: un importe de 18 cifras no pierde los céntimos por el camino.
 */
export function money(v) {
  if (v === null || v === undefined || v === '') return '—';
  if (typeof v === 'bigint') return fmt2.format(v);
  if (typeof v === 'string' && DECIMAL.test(v.trim())) return fmt2.format(v.trim());
  const n = typeof v === 'number' ? v : Number(v);
  return Number.isFinite(n) ? fmt2.format(n) : '—';
}

/** Cantidad entera → «1.250». */
export function qty(v) {
  if (v === null || v === undefined || v === '') return '—';
  const n = Number(v);
  return Number.isFinite(n) ? fmt0.format(n) : '—';
}

/** Milisegundos con 3 decimales → «0,215 ms». */
export function ms(v) {
  const n = Number(v);
  return Number.isFinite(n) ? `${fmt3.format(n)} ms` : '—';
}

/** Porcentaje con signo → «+0,35 %». */
export function pct(v) {
  if (!Number.isFinite(v)) return '';
  const s = v > 0 ? '+' : v < 0 ? '−' : '±';
  return `${s}${fmt2.format(Math.abs(v))} %`;
}

/** Diferencia con signo → «+0,05» / «−1,20». */
export function signed(v) {
  if (!Number.isFinite(v)) return '';
  const s = v > 0 ? '+' : v < 0 ? '−' : '±';
  return `${s}${fmt2.format(Math.abs(v))}`;
}

/** ISO-8601 con micro o nanosegundos → milisegundos de época. */
export function parseIso(iso) {
  if (!iso) return NaN;
  return Date.parse(String(iso).replace(/(\.\d{3})\d+/, '$1'));
}

const pad = (n, w = 2) => String(n).padStart(w, '0');

/** Sello de reloj fechador: «14:32:06.981». */
export function clock(t) {
  if (!Number.isFinite(t)) return '—';
  const d = new Date(t);
  return `${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}.${pad(d.getMilliseconds(), 3)}`;
}

/** Hora corta: «14:32:06». */
export function hms(t) {
  if (!Number.isFinite(t)) return '—';
  const d = new Date(t);
  return `${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`;
}

/** Cuenta atrás «00:14». */
export function countdown(msLeft) {
  const s = Math.max(0, Math.ceil(msLeft / 1000));
  return `${pad(Math.floor(s / 60))}:${pad(s % 60)}`;
}

/** Acepta «100,05» o «100.05» → «100.05» (string con punto) o null si no es válido. */
export function normalizePrice(input) {
  const s = String(input ?? '').trim().replace(/\s/g, '').replace(',', '.');
  if (!/^\d+(\.\d{1,2})?$/.test(s)) return null;
  const [i, d = ''] = s.split('.');
  // Sin pasar por Number: los ceros a la izquierda se quitan como texto y la parte entera no pierde cifras.
  return `${i.replace(/^0+(?=\d)/, '')}.${d.padEnd(2, '0')}`;
}

/** Precio en céntimos enteros (para redondeos de los presets, sin flotantes acumulados). */
export function toCents(price) {
  const s = normalizePrice(price);
  if (!s) return NaN;
  const [i, d] = s.split('.');
  return Number(i) * 100 + Number(d);
}

/** Precio en céntimos como BigInt: aritmética exacta para importes que no caben en un Number. */
export function toCentsBig(price) {
  const s = normalizePrice(price);
  if (!s) return null;
  const [i, d] = s.split('.');
  return BigInt(i) * 100n + BigInt(d);
}

/** Céntimos BigInt → string decimal «1234.05» (lo que espera {@link money}). */
export function fromCentsBig(c) {
  const sign = c < 0n ? '-' : '';
  const a = c < 0n ? -c : c;
  return `${sign}${a / 100n}.${String(a % 100n).padStart(2, '0')}`;
}

export function fromCents(c) {
  const sign = c < 0 ? '-' : '';
  const a = Math.abs(Math.round(c));
  return `${sign}${Math.floor(a / 100)}.${pad(a % 100)}`;
}

/** Normaliza un precio de nivel a clave estable («100.1» → «100.10»). */
export function priceKey(p) {
  const c = toCents(p);
  return Number.isFinite(c) ? fromCents(c) : String(p);
}
