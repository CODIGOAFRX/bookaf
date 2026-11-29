// «Cómo funciona»: cada afirmación va emparejada con su prueba, sacada en vivo del sistema.
import { state, on, h, setText, throttle } from './core.js';
import { money, qty, ms, clock, parseIso } from './format.js';
import { integrityDelta, getEntries } from './ledger.js';
import { esDetail } from './ticket.js';

const list = document.getElementById('claims');

const live = {
  trace: null,       // última traza de usuario (REST/WS/CLI)
  trade: null,
  rejection: null,
  halt: null,
  replay: null,
};

const press = (sel) => () => document.querySelector(sel)?.click();

const CLAIMS = [
  {
    id: 'hex',
    title: 'El dominio no conoce la base de datos',
    text: 'La casación, el riesgo, el breaker y los asientos viven en un módulo Java sin dependencias. Hablan con interfaces (puertos) de la capa de aplicación; qué clase hay detrás lo decide el arranque: memoria o PostgreSQL.',
    proofTitle: 'Última traza: puerto → adaptador real',
    action: ['Lanzar una orden', press('[data-preset="limit"]')],
    proof() {
      const t = live.trace;
      if (!t) return null;
      const pairs = [...new Map(t.outs.map((s) => [s.port, s.adapter])).entries()].slice(0, 5);
      const profile = state.system ? `perfil ${state.system.profile}` : '';
      return [`${profile} · traza ${t.traceId.slice(0, 8)}`, ...pairs.map(([p, a]) => `${p} → ${a}`)];
    },
  },
  {
    id: 'pt',
    title: 'Prioridad precio-tiempo',
    text: 'El mejor precio casa primero. A igual precio, gana la orden que llegó antes: el libro guarda cada nivel como una cola FIFO.',
    proofTitle: 'Último trade observado',
    action: ['Market que barre 3 niveles', press('[data-preset="sweep"]')],
    proof() {
      const p = live.trade;
      if (!p) return null;
      const maker = p.aggressor === 'BUY' ? `${p.sellOrderId} (${p.sellAccount})` : `${p.buyOrderId} (${p.buyAccount})`;
      return [
        `${p.tradeId} · ${qty(p.quantity)} ${p.ticker} @ ${money(p.price)} · ${clock(parseIso(p.executedAt))}`,
        `agresor ${p.aggressor === 'BUY' ? 'comprador' : 'vendedor'}; casa contra la orden en cola ${maker}`,
        `secuencia ${p.sequence}`,
      ];
    },
  },
  {
    id: 'risk',
    title: 'Riesgo pre-trade',
    text: 'Antes de tocar el libro se comprueban el poder de compra, los títulos disponibles, la exposición máxima de la cuenta y el fat-finger (DEMO-1 no puede alejarse más de un 5 % del último precio).',
    proofTitle: 'Último rechazo del riesgo',
    action: ['Fat-finger bloqueada', press('[data-preset="fat"]')],
    proof() {
      const r = live.rejection;
      if (!r) return null;
      // El detalle llega en formato técnico («101050.50 EUR»): se pasa a es-ES como en la ficha.
      return [`${r.orderId} ${r.accountId} ${r.ticker} · ${r.reason}`, r.detail ? esDetail(r.detail) : ''].filter(Boolean);
    },
  },
  {
    id: 'luld',
    title: 'Banda LULD y halt',
    text: 'Antes de cada ejecución, el dominio comprueba que el precio cabe en ±10 % del precio de referencia (el más antiguo de la ventana de 30 segundos). Si no cabe, esa ejecución no ocurre y el valor se detiene 15 segundos: las órdenes nuevas reciben 409 MARKET_HALTED. Después vuelve a OPEN solo.',
    proofTitle: 'Último halt',
    action: ['Flash Crash −12 %', press('[data-chaos="crash"]')],
    proof() {
      const p = live.halt;
      if (!p) return null;
      return [
        `${p.ticker} HALTED hasta ${clock(parseIso(p.until)).slice(0, 8)}`,
        p.referencePrice ? `ejecución frenada a ${money(p.triggerPrice)}, fuera de ±10 % sobre ${money(p.referencePrice)}` : '',
        state.haltedUntil[p.ticker] ? 'sigue detenido ahora mismo' : 'ya ha vuelto a OPEN',
      ].filter(Boolean);
    },
  },
  {
    id: 'ledger',
    title: 'Doble partida con hash encadenado',
    text: 'Cada trade genera un asiento cuyos débitos y créditos suman lo mismo, con la comisión de 5 pb redondeada hacia abajo. Cada asiento guarda el hash del anterior: alterar uno rompe la cadena y la verificación lo señala.',
    proofTitle: '/api/ledger/integrity ahora',
    action: null,
    proof() {
      const d = state.integrity;
      if (!d) return null;
      const { eur, allZero } = integrityDelta(d);
      const last = getEntries()[0];
      return [
        `${qty(d.entries)} asientos · ΣD − ΣC = ${money(eur)} EUR${allZero ? ' en todos los activos' : ' · DESCUADRE'}`,
        `cadena ${d.chainIntact ? 'íntegra' : `rota en ${d.firstBrokenSequence}`}`,
        last ? `${last.id}: prev ${last.previousHash.slice(0, 10)}… → hash ${last.hash.slice(0, 10)}…` : '',
      ].filter(Boolean);
    },
  },
  {
    id: 'idem',
    title: 'Idempotencia',
    text: 'Si se corta la red y reenvías la misma orden con la misma Idempotency-Key, el servidor devuelve la respuesta original con Idempotent-Replayed: true y no crea otra orden. La misma clave con otro contenido es un 422.',
    proofTitle: 'Última repetición desde esta pestaña',
    action: ['Repetir con la misma clave', press('[data-preset="replay"]')],
    proof() {
      const r = live.replay;
      if (!r) return null;
      return [`Idempotency-Key ${r.key}`, `HTTP 200 · Idempotent-Replayed: true · misma orden ${r.order.id}`];
    },
  },
  {
    id: 'outbox',
    title: 'Los eventos salen tras el commit',
    text: 'Ningún evento sale de una transacción que no ha confirmado. Con PostgreSQL se escriben en una tabla outbox dentro de la misma transacción y un relay los publica; en memoria, el publicador los retiene hasta el commit.',
    proofTitle: 'Publicador en la última traza',
    action: null,
    proof() {
      const t = live.trace;
      if (!t) return null;
      const pub = t.outs.filter((s) => s.port === 'EventPublisher');
      const tx = t.outs.find((s) => s.port === 'TransactionRunner');
      if (!pub.length) return [`perfil ${state.system?.profile ?? '—'}`, 'la última traza no publicó eventos'];
      return [
        `EventPublisher → ${pub[0].adapter} · ${pub.length} eventos`,
        tx ? `dentro de ${tx.adapter} (paso ${tx.step}, ${ms(tx.durationMs)})` : '',
      ].filter(Boolean);
    },
  },
  {
    id: 'arch',
    title: 'Las capas no se saltan (ArchUnit)',
    text: 'Los tests de ArchUnit rompen el build si el dominio importa Spring, JPA o Jackson, o si un adaptador depende de otro. En vivo se ve lo mismo: cada traza entra por un adaptador, pasa por un puerto de entrada y solo sale por puertos de salida.',
    proofTitle: 'Orden de capas de la última traza',
    action: null,
    proof() {
      const t = live.trace;
      if (!t) return null;
      // Regla real: el paso 1 es el adaptador driving y no vuelve a aparecer; el resto solo son puertos
      // (in u out). Un caso de uso puede llamar a otro (el caos usa el de enviar orden): eso es PORT_IN anidado.
      const layers = t.steps.map((s) => s.layer);
      const hasDriving = layers[0] === 'DRIVING_ADAPTER';
      const rest = hasDriving ? layers.slice(1) : layers;
      const ok = !rest.includes('DRIVING_ADAPTER') && rest.every((l) => l === 'PORT_IN' || l === 'PORT_OUT') && rest[0] === 'PORT_IN';
      const ins = rest.filter((l) => l === 'PORT_IN').length;
      const outs = rest.filter((l) => l === 'PORT_OUT').length;
      return [
        `${layers.length} pasos: ${hasDriving ? 'DRIVING_ADAPTER → ' : ''}${ins} × PORT_IN → ${outs} × PORT_OUT`,
        ins > 1 ? `${ins - 1} ${ins - 1 === 1 ? 'caso de uso anidado' : 'casos de uso anidados'} (un caso de uso que llama a otro por su puerto)` : '',
        ok ? 'cumple: el adaptador solo entra por un puerto y el resto son puertos' : 'NO cumple: hay un adaptador driving fuera del paso 1 o una capa desconocida',
      ].filter(Boolean);
    },
  },
];

const proofEls = new Map();

function build() {
  for (const c of CLAIMS) {
    const v = h('div', { class: 'proof__v' });
    const btn = c.action ? h('button', { type: 'button', class: 'btn-ghost', onclick: c.action[1] }, c.action[0]) : null;
    proofEls.set(c.id, { v, btn });
    // Una fila de la tabla comparativa del artículo: la afirmación a la izquierda y su prueba en vivo a la derecha.
    list.append(h('tr', { class: 'claim' },
      h('td', { class: 'claim__a' }, h('h3', {}, c.title), h('p', {}, c.text)),
      h('td', { class: 'claim__p' },
        h('div', { class: 'proof', role: 'group', 'aria-label': `Prueba: ${c.proofTitle}` },
          h('span', { class: 'proof__k' }, c.proofTitle), v, btn))));
  }
}

function paint() {
  for (const c of CLAIMS) {
    const { v } = proofEls.get(c.id);
    const lines = c.proof();
    v.classList.toggle('wait', !lines);
    if (!lines) { setText(v, c.action ? 'Aún no ha pasado en esta sesión. Pruébalo con el botón.' : 'Esperando datos…'); continue; }
    v.replaceChildren(...lines.flatMap((l, i) => (i ? [h('br'), l] : [l])));
  }
}

const schedule = throttle(paint, 500);

on('trace', (t) => { if (!t.sim) { live.trace = t; schedule(); } });
on('sse:trade.executed', ({ payload }) => { live.trade = payload; schedule(); });
on('sse:order.rejected', ({ payload }) => { live.rejection = payload; schedule(); });
on('sse:market.halted', ({ payload }) => { live.halt = payload; schedule(); });
on('my-order', (r) => { if (r.replayed) { live.replay = r; schedule(); } });
on('integrity', schedule);
on('system', schedule);
on('halt', schedule);
on('reset', () => { live.trade = null; live.rejection = null; live.halt = null; live.replay = null; schedule(); });

build();
paint();
