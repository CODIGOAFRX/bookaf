# BookAF

Motor de órdenes bursátiles con riesgo pre-trade y contabilidad de doble partida. Hecho en **Java 21, Spring Boot y Maven multimódulo**, con **arquitectura hexagonal estricta** y un frontend en HTML, CSS y JS vanilla servido desde `bookaf-bootstrap/src/main/resources/static`.

Todo el texto de la web, los comentarios, los ADRs y los mensajes van en español de España.

## Sistema de 3 agentes

| Agente | Archivo | Modelo | Esfuerzo | Papel |
|---|---|---|---|---|
| `orchestrator` | `.claude/agents/orchestrator.md` | Opus 5.5 | alto | Director técnico: arquitectura, puertos, dominio, ADRs y plan. Delega y cierra fases. |
| `developer` | `.claude/agents/developer.md` | Opus 5.5 | medio | Escribe el código de producción del backend y el frontend. |
| `tester` | `.claude/agents/tester.md` | Opus 5.5 | medio | Escribe y ejecuta los tests y la QA de UI, y reporta VERDE o ROJO. |

**Arranque:** `npx -y @anthropic-ai/claude-code@latest --agent orchestrator`. El orquestador tiene que ser el hilo principal porque un subagente no puede lanzar otros subagentes.

**Ciclo de cada fase:**
1. El orquestador divide la fase en tareas atómicas con su contrato (firmas, invariantes, módulo, criterio de aceptación) y las apunta en `docs/plan.md`.
2. El `developer` implementa la tarea y compila con `mvn verify` en su módulo.
3. El `tester` la verifica. Si sale ROJO, el orquestador devuelve los fallos concretos al developer y se repite.
4. La fase solo se cierra cuando el tester da VERDE.

**Subagentes de apoyo** (VoltAgent, para consultas puntuales): `java-architect`, `spring-boot-engineer`, `postgres-pro`, `frontend-developer` y `code-reviewer`. Los `impeccable-*` llegan con la skill impeccable.

## Reglas de arquitectura (las comprueba ArchUnit)

- `bookaf-domain` no tiene dependencias de producción: ni Spring, ni Jakarta, ni JPA, ni Jackson, ni Lombok.
- `bookaf-application` depende solo de `bookaf-domain`. Contiene los puertos `port.in` (casos de uso) y `port.out` (driven).
- Los adaptadores `bookaf-adapters/bookaf-adapter-in-*` y `bookaf-adapter-out-*` no dependen entre sí.
- El cableado y los decoradores de trazado de puertos (`port.touched`) viven solo en `bookaf-bootstrap`.
- El dinero y las cantidades usan aritmética exacta (`BigDecimal` con escala fija o unidades enteras). Nunca `double`.
- El perfil `memory` es el de por defecto y arranca sin Docker. El perfil `postgres` usa Flyway y JPA, y la tabla `ledger_entries` es inmutable.

## Skills de este proyecto

**Proyecto** (`.claude/skills/`, `.claude/agents/`, `.claude/settings.json`):

| Herramienta | Cuándo usarla |
|---|---|
| `impeccable` | Para cualquier trabajo de diseño o UI. Se configura con `/impeccable init` (crea PRODUCT.md y DESIGN.md). Antes de cerrar el frontend, `/impeccable audit`; como pasada final, `/impeccable polish`. Su hook (en `settings.local.json`) revisa la UI tras cada edición. |
| `modern-web-guidance` | **Antes de escribir HTML, CSS o JS de interfaz**: diálogos, popovers, formularios, view transitions, container queries, rendimiento. |
| `emil-design-eng` | Micro-interacciones: estados de pulsación y hover, timing y transiciones frente a keyframes. Por ejemplo, el destello del libro al casar una orden. |
| `review-animations` | Para revisar el movimiento cuando ya está hecho (el hexágono en vivo, la profundidad del libro). |
| `break-ui` | Para probar pantallas con datos extremos: tickers largos, cifras enormes, libro vacío, móvil. |
| `untangle-codebase`, `prune-tests` (Caldo AI) | Para desenredar código que ha crecido sin orden y quitar tests que no protegen nada. |
| `chrome-extensions` | Llega con modern-web-guidance. Aquí no se usa. |
| `scroll-world` (plugin, ámbito de proyecto) | Para experiencias de scroll con imagen o vídeo generados. **Usa servicios de pago: no generes nada sin preguntar antes.** |
| Subagentes `orchestrator`, `developer`, `tester` + `java-architect`, `spring-boot-engineer`, `postgres-pro`, `frontend-developer`, `code-reviewer` + `impeccable-*` | Mira la sección de agentes. |

**Usuario** (`~/.claude/skills/` y plugins de usuario):

| Herramienta | Cuándo usarla |
|---|---|
| `taste-skill` (plugin) | Dirección de arte y reglas contra lo que parece «hecho por IA». Prioritaria junto a impeccable. |
| `ui-ux-pro-max` (+ `design`, `design-system`, `ui-styling`, `brand`, `banner-design`, `slides`) | Para consultar paletas, pares tipográficos y guías de UX antes de decidir. |
| `web-design-guidelines` | Para auditar contra las Web Interface Guidelines de Vercel. |
| `playwright-cli` | Para abrir la app en un navegador real, hacer capturas y probar flujos (`playwright-cli.cmd`). |
| `find-skills` | Para buscar e instalar skills cuando falte algo. |

**Omitidos a propósito:** n8n MCP y LightRAG, que no aplican aquí.

Antes de dar por terminado un cambio visual: capturas a 1440×900 y 390×844 y `/impeccable audit`.

## Notas de este portátil

- El CLI `claude` no está en el PATH: se usa `npx -y @anthropic-ai/claude-code@latest <comando>`.
- PowerShell tiene bloqueados los `.ps1`: usa `npm.cmd`, `npx.cmd`, `mvn.cmd` y `playwright-cli.cmd`.
- Entorno comprobado: JDK Temurin 21.0.12, Maven 3.9.16, Docker 29.9, Node 26, Python 3.13 (`python`, no `python3`).
