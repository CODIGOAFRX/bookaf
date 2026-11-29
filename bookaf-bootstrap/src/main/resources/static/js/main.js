// Arranque: módulos de vista, datos iniciales y conexión SSE.
import { loadTickers, loadAll } from './market.js';
import './topbar.js';
import './book.js';
import './corro.js';
import './tarjeta.js';
import './ticket.js';
import './chaos.js';
import './ledger.js';
import './log.js';
import './como.js';
import './tabs.js';
import { connect } from './sse.js';

// El SSE se abre primero para no perder eventos entre el snapshot y la suscripción.
connect();
await loadTickers();
await loadAll();
document.documentElement.dataset.ready = 'true';
