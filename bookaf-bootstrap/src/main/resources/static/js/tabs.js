// Pestañas de la franja inferior (patrón WAI-ARIA con tabindex itinerante; la selección sigue al foco).
import { on } from './core.js';

const list = document.getElementById('tabs');
const tabs = [...list.querySelectorAll('[role="tab"]')];
const panels = tabs.map((t) => document.querySelector(`[aria-labelledby="${t.id}"]`));

export function selectTab(id, { focus = false } = {}) {
  tabs.forEach((t, i) => {
    const sel = t.id === id;
    t.setAttribute('aria-selected', String(sel));
    t.tabIndex = sel ? 0 : -1;
    panels[i].hidden = !sel;
    if (sel && focus) t.focus();
  });
  const t = tabs.find((x) => x.id === id);
  t?.scrollIntoView({ block: 'nearest', inline: 'nearest' });
}

list.addEventListener('click', (e) => {
  const t = e.target.closest('[role="tab"]');
  if (t) selectTab(t.id);
});

list.addEventListener('keydown', (e) => {
  const i = tabs.findIndex((t) => t.getAttribute('aria-selected') === 'true');
  let n = null;
  if (e.key === 'ArrowRight') n = (i + 1) % tabs.length;
  else if (e.key === 'ArrowLeft') n = (i - 1 + tabs.length) % tabs.length;
  else if (e.key === 'Home') n = 0;
  else if (e.key === 'End') n = tabs.length - 1;
  if (n === null) return;
  e.preventDefault();
  selectTab(tabs[n].id, { focus: true });
});

/* Otros módulos (placa de integridad, enlace «Cómo funciona») abren una pestaña y llevan el foco a ella. */
on('open-tab', (name) => {
  selectTab(`tab-${name}`, { focus: true });
  document.getElementById(`tab-${name}`)?.scrollIntoView({ block: 'center', behavior: matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth' });
});
