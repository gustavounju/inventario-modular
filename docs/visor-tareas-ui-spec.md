# SPEC-UI-VISOR: Contrato Técnico y Visual del Visor de Tareas Técnicas (`/admin/tareas/visor`)

- **Estado:** VALIDADO (Auditoría SDD sobre `tareas-visor.html` y `visor-kanban.css`)
- **Fecha:** 2026-12-03
- **Ruta principal:** `GET /admin/tareas/visor`
- **Vista Thymeleaf:** `src/main/resources/templates/admin/tareas-visor.html`
- **Hoja de estilos:** `src/main/resources/static/css/visor-kanban.css` (complementa `admin.css`)
- **Controlador:** `ar.gov.justiciajujuy.sanpedro.inventario.web.TareaTecnicaPageController`
- **Scripts acoplados:** `visor-cmd.js`, `electoral-bar.js`, `visor-live.js`, `visor-dnd.js`
- **Requiere migración Flyway:** No

---

## 1. Contrato del Modelo Thymeleaf (`TareaTecnicaPageController.java` + `AdminNavModelAdvice.java`)

Toda modificación de `tareas-visor.html` debe respetar sin alterar las variables del modelo ni las rutas expuestas por `TareaTecnicaPageController`.

### 1.1 Rutas y Acciones del Controlador
| Método | Ruta | Uso desde la vista / scripts |
| :--- | :--- | :--- |
| `GET` | `/admin/tareas/visor` | Render principal (`return "admin/tareas-visor"`). Query params opcionales: `fecha`, `todas`, `estado`, `equipoId`, `responsable`, `creado`. |
| `POST` | `/admin/tareas` | Creación de nueva tarea (`origen=visor`). |
| `POST` | `/admin/tareas/{id}` | Actualización de tarea (`origen=visor`). |
| `POST` | `/admin/tareas/{id}/tomar` | Asignación / toma de tarea (botón rápido y `visor-dnd.js` / `visor-cmd.js`). |
| `POST` | `/admin/tareas/{id}/estado` | Cambio de estado + nota de cierre (`observacionesCierre`, `responsable`, `origen=visor`). |
| `POST` | `/admin/tareas/{id}/soltar` | Liberar tarea hacia `PENDIENTE` sin responsable. |
| `POST` | `/admin/tareas/{id}/comentarios` | Agregar comentario (`comentario`, `origen=visor`). |
| `POST` | `/admin/tareas/{id}/stock` | Registrar uso/reserva de componente de stock. |
| `POST` | `/admin/tareas/{id}/stock/{usoStockId}/instalar` | Instalar stock reservado en equipo. |
| `GET` | `/api/v1/tareas/estadisticas-rendimiento` | Polling/cambio de rango desde `electoral-bar.js` (`rango`, `fecha`). |
| `GET` | `/api/v1/tareas/solicitantes` | Autocompletado de solicitantes AD (`q`). |
| `GET` / `POST` | `/api/v1/tareas/conciliacion/analisis` y `/aplicar` | Conciliación de tareas en PC genérica. |
| `POST` | `/api/v1/sistema/ad/sincronizar` | Sincronización manual de Active Directory. |
| `GET` | `/api/v1/movil/tecnicos-conectados` | Polling cada 10s de presencia APK desde `visor-live.js`. |

### 1.2 Variables de Modelo (`model.addAttribute`) y Expresiones `${...}`
Expuestas en `TareaTecnicaPageController.prepararModelo(...)` y `visorTareas(...)`:

| Variable | Tipo | Expresiones / Uso en `tareas-visor.html` |
| :--- | :--- | :--- |
| `tareas` | `List<TareaTecnicaDetalle>` | `${tareas}`, filtros SpEL por `estado.name()` y `responsable`; campos `id`, `titulo`, `descripcion`, `tieneDescripcionDiferente()`, `tieneCierreDiferente()`, `observacionesCierre`, `tipo.etiqueta`, `prioridad`, `estado`, `equipoNombre`, `equipoEstadoCiclo`, `esTrabajoInterno()`, `solicitanteNombre`, `solicitanteUsername`, `solicitanteFuero`, `responsable`, `creadoEn`, `cerradoEn`. |
| `comentariosPorTarea` | `Map<Long, List<TareaComentarioDetalle>>` | `${comentariosPorTarea[tarea.id]}` (badges de conteo y modales `#comments-modal-{id}`). |
| `stockPorTarea` | `Map<Long, List<TareaStockUsoDetalle>>` | `${stockPorTarea[tarea.id]}` (badges de conteo y modales `#stock-modal-visor-{id}`). |
| `resumenTareas` | `ResumenTareasDia` | `${resumenTareas.total}` en `.kanban-total-num`. |
| `estadisticasRendimiento` | `EstadisticasRendimientoTecnico` | `${estadisticasRendimiento.rango}`, `totalRealizadas`, `totalPendientes`, `pendientesDetalle.enProceso`, `pendientesDetalle.sinAsignar`, `telefonista.*`, `tecnicos` (`username`, `nombreVisible`, `color`, `realizadas`, `porcentajeDeRealizadas`). |
| `tareaForm` | `TareaForm` | Binding del modal de creación `#modal-nueva-tarea`. |
| `estadosTarea` | `EstadoTareaTecnica[]` | Opciones de `<select name="estado">` y filtro. |
| `prioridadesTarea` | `PrioridadTareaTecnica[]` | Opciones de prioridad en creación. |
| `tiposTarea` | `TipoTareaTecnica[]` | Opciones de tipo en creación. |
| `filtroEstado`, `filtroEquipoId`, `filtroResponsable`, `filtroFecha`, `esModoTodas`, `fechaHoy`, `esFiltroActivo` | Filtros de vista | Estado activo del botón Filtros, inputs del modal de filtros y pie de columna cerrada. |
| `puedeEditarTareas`, `puedeAsignarResponsable`, `esSoloMovil`, `esAdministrador`, `usuarioActual` | Permisos / Sesión | `body[data-is-admin]`, `draggable`, visibilidad de botones de edición, acciones rápidas y Lockdown. |
| `tecnicosConectados` | `List<TecnicoConectadoDto>` | Chips APK en `#apk-chips-list` (`username`, `nombreVisible`, `fuero`, `esApk`, `iniciales`). |
| `stockDisponibleParaTareas`, `equipos`, `equipoGenericoId`, `solicitantes`, `fuerosDisponibles`, `tecnicosAsignables`, `usuariosFrecuentes` | Catálogos (vacíos si no autenticado) | Selectores en modales de nueva tarea, filtros, DnD (`asignar`/`resolver`) y stock. |
| `creado`, `error`, `mensajeExito` | Flash / Query feedback | Alertas superiores de éxito y error. |

Expuestas globalmente por `AdminNavModelAdvice` y Spring Security:
- `_csrf` (`${_csrf.token}`, `${_csrf.headerName}`) en `<meta name="csrf-token">` y `<meta name="csrf-header">`.
- `currentUser`, `username`, `runtimeMode` (`modoTrabajo`, `mensaje`).

---

## 2. Contrato del DOM y Eventos JS

Todos los selectores listados abajo son **invariantes contractuales**. Renombrar o eliminar cualquiera rompe interactividad sin error de compilación.

### 2.1 Invariantes globales (`<head>` y `<body>`)
- `meta[name="csrf-token"]` y `meta[name="csrf-header"]` → consumidos por `visor-cmd.js` y `visor-dnd.js`.
- `body[data-base]` y `body[data-is-admin]` → consumidos por `visor-cmd.js` (`base`, `isAdmin`) y `visor-dnd.js` (`dataset.base`, `dataset.isAdmin`).

### 2.2 `visor-cmd.js` (Centro de Comando Compacto + Lectura viva del Kanban)
- **Contenedores e IDs obligatorios:**
  - `#visor-compact-workspace`, `#kanban-board`, `#btn-toggle-visor-mode`
  - `#vc-cnt-pendientes`, `#vc-cnt-todas`, `#vc-btn-ranking`
  - `#vc-user-select`, `#vc-quick-search`
  - `#vc-stats-drawer`, `#vc-stats-cols`, `#vc-user-stats-card`
  - `#vc-sec-pending`, `#vc-lbl-pending-count`, `#vc-tbody-pending`
  - `#vc-sec-done`, `#vc-head-done`, `#vc-lbl-done-count`, `#vc-wrap-done`, `#vc-tbody-done`
  - `#vc-sec-cancelled`, `#vc-head-cancelled`, `#vc-lbl-cancelled-count`, `#vc-wrap-cancelled`, `#vc-tbody-cancelled`
  - Modales por tarea: `#comments-modal-{id}` (con `.kcomment`, `.kcomment-author`, `.kcomment-date`, `.kcomment-text`) y `#stock-modal-visor-{id}` (con `.kstock-item`).
- **Contrato crítico de extracción desde `#kanban-board`:**
  - Columnas: `.kanban-col[data-status]` (`PENDIENTE`, `EN_PROCESO`, `CERRADA`, `CANCELADA`).
  - Tarjetas: `.kcard` con `data-id`, `data-responsable`, `data-fuero`, `data-usuario`.
  - Dentro de cada `.kcard`:
    - `.kcard-title`, `.kcard-desc`
    - `.kcard-header .kbadge` (el primer `.kbadge` que NO sea `--priority`, `--done`, `--cancelled` ni texto `'PC Disponible'` define `tipo`; `.kbadge--priority` define `prioridad`).
    - `.kcard-meta-item` (**el primer `.kcard-meta-item` DEBE ser siempre `equipoNombre`**).
    - `.kcard-meta-item--solicitante`, `.kcard-meta-item--fuero`, `.kcard-meta-item--assignee`, `.kcard-meta-item--date`.
    - `.kcard-badge-btn--stock`.
- **Atributos delegados en eventos:** `[data-vc-scope]`, `[data-vc-toggle-ranking]`, `[data-select-user]`, `[data-row-id]`, `[data-vc-action]`, `[data-vc-comment-form]`, `[data-vc-close-form]`.

### 2.3 `electoral-bar.js` (Panel de Rendimiento Técnico)
- **IDs obligatorios:** `#electoral-tracker-card`, `#kfilter-fecha`, `#rend-kpi-resueltas`, `#rend-kpi-en-proceso`, `#rend-kpi-sin-asignar`, `#electoral-telefonia-bar`, `#electoral-telefonia-operator`, `#electoral-tel-periodo`, `#electoral-tel-hoy`, `#electoral-tel-total`, además de los modales `#modal-dnd-asignar`, `#form-dnd-asignar`, `#modal-dnd-resolver`, `#form-dnd-resolver`, `#modal-dnd-cancelar`, `#form-dnd-cancelar`.
- **Clases y atributos gancho:** `.electoral-range-btn[data-range]`, `.electoral-chip` (`[data-pending="true"]`, `[data-username]`, `[data-idx]`, `[data-color]`), `.electoral-legend`, `.kcard` (para filtrado con `.is-filtered-out` / `.is-active-filter`).
- **IDs creados dinámicamente por el script:** `#electoral-segment-tasks-panel`, `#electoral-active-filter-badge`.

### 2.4 `visor-live.js` (Auto-refresh cada 30s + Presencia APK cada 10s)
- **IDs obligatorios:** `#visor-live`, `#visor-live-status`, `#apk-chips-list`.
- **Selectores reemplazados en caliente:** `.kanban-total-pill`, `.kanban-board`, `#apk-chips-list` (pausa automáticamente si existe `dialog[open]` o foco en `<form>`).
- **Interacción APK:** `.apk-chip[data-username]` resalta/atenúa `.kcard` con `.is-highlighted` / `.is-dimmed`.

### 2.5 `visor-dnd.js` (Drag & Drop entre columnas Kanban)
- **Elementos arrastrables y zonas de drop:** `.kcard` (`draggable="true"`, `dataset.id`, `dataset.responsable`) y `.kanban-col` (`dataset.status`).
- **Exclusión de arrastre:** `button, input, select, textarea, a, .kcard-actions, .kcard-badges`.
- **Clases de estado visual:** `.is-dragging` en `.kcard`, `.drag-over` en `.kanban-col`.
- **Modales de transición:** `#modal-dnd-asignar` (`#form-dnd-asignar`), `#modal-dnd-resolver` (`#form-dnd-resolver`), `#modal-dnd-cancelar` (`#form-dnd-cancelar`).

---

## 3. Contrato Visual (Design Tokens y Reglas Responsive)

Definido en el bloque institucional de `src/main/resources/static/css/visor-kanban.css`.

### 3.1 Paleta Institucional (Alto Contraste — Claro y Oscuro)
| Token | Valor Claro | Valor Oscuro (`[data-theme="dark"]`) | Uso Semántico |
| :--- | :--- | :--- | :--- |
| `--v-navy` | `#0f172a` | `#0f172a` | Texto primario, pill total, botones hover, pastilla de técnico asignado (claro), cabecera institucional. |
| `--v-cyan` | `#014760` | `#014760` | Acento institucional primario, CTAs principales, borde superior de columna *En proceso*, badge de fuero/tipo. |
| `--v-sky` | `#38bdf8` | `#38bdf8` | Foco de teclado (`:focus-visible`), número destacado en pill total, acento principal en tema oscuro. |
| `--v-emerald` | `#10b981` | `#10b981` | Estado *Terminadas/Resueltas*, checkbox *En vivo*, botón de cierre rápido y KPI *Resueltas*. |
| `--v-amber` | `#d97706` | `#d97706` | Estado *Nuevas (Sin asignar)* y prioridad `MEDIA`. |
| `--v-crimson` | `#dc2626` | `#dc2626` | Prioridad `ALTA` y acciones destructivas. |
| `--v-canvas` / `--v-surface` / `--v-well` | `#f3f6fa` / `#ffffff` / `#f8fafc` | `#090f1c` / `#0f172a` / `#152036` | Fondo general, tarjetas elevadas y pocillos de columna/tabla. |

### 3.2 Tipografía y Jerarquía de Tarjetas (`.kcard`)
- **Familia:** `'Plus Jakarta Sans', 'Inter', 'Segoe UI', system-ui, sans-serif`; IDs y métricas numéricas con `font-variant-numeric: tabular-nums` y `'JetBrains Mono', ui-monospace, Consolas, monospace`.
- **Jerarquía de 4 niveles por tarjeta:**
  1. **Banda superior (`.kcard-header`):** `#ID` monoespaciado + badge de tipo (`.kbadge--tipo`) + badge de prioridad (`.kbadge--alta` / `media` / `baja`) o estado cierre (`.kbadge--done`, `.kbadge--disponible`).
  2. **Cuerpo focal:** `.kcard-title` (`0.9rem`, peso `700`) + `.kcard-desc` opcional (máx. 2 líneas).
  3. **Metadatos estructurados (`.kcard-meta`):** equipo (1.º ítem), solicitante, sector/fuero (`.kcard-meta-item--fuero`), técnico asignado (`.kcard-meta-item--assignee`) y fecha/hora alineada a la derecha (`.kcard-meta-item--date`).
  4. **Pie operativo:** `.kcard-badges` (comentarios/stock) + `.kcard-actions` (acciones rápidas).
- **Estados vacíos (`.kanban-empty`):** caja con borde discontinuo, icono discreto vía `::before` (`○` general, `✓` en *Terminadas*) y texto de dirección.

### 3.3 Reglas Responsive y Accesibilidad
- `body:has(.kanban-shell)` aplica `overflow-x: clip` para impedir desbordes horizontales accidentales.
- **Tablero Kanban (`.kanban-board`):**
  - `> 1240px`: `repeat(4, minmax(0, 1fr))`
  - `<= 1240px`: `repeat(2, minmax(0, 1fr))`
  - `<= 680px`: `minmax(0, 1fr)`
- **Barra superior (`.kanban-topbar--single`):** una sola línea en escritorio; `flex-wrap: wrap` en `<= 1120px`.
- **Panel KPI (`.rend-kpi-grid`):** 4 columnas en escritorio, 2 columnas en `<= 900px`.
- **Centro de Comando (`.vc-workspace`):** `.vc-table-wrap` con scroll horizontal contenido en pantallas angostas; `.vc-stats-cols` pasa a 1 columna y `.vc-select`/`.vc-search` a `100%` en `<= 900px`.
- **Accesibilidad:** anillo `:focus-visible` de `2px solid #38bdf8` y soporte `@media (prefers-reduced-motion: reduce)`.

---

## 4. Resultado de Auditoría SDD (`git diff` vs. Contratos)

| Eje Auditado | Resultado | Detalle |
| :--- | :--- | :--- |
| **Controlador (`TareaTecnicaPageController.java`)** | ✅ Sin cambios | 0 líneas modificadas; todas las rutas, firmas y atributos del modelo intactos. |
| **Bindings Thymeleaf (`tareas-visor.html`)** | ✅ 100 % conformes | Solo se agregaron clases CSS (`kbadge--tipo`, `kbadge--disponible`, `kanban-col-footer-link`) y la fuente `Plus Jakarta Sans`; ningún `th:*` fue alterado o eliminado. |
| **IDs consultados por los 4 scripts JS** | ✅ 39 / 39 verificados | Todos los IDs de `visor-cmd.js` (20), `electoral-bar.js` (10), `visor-live.js` (3) y `visor-dnd.js` (6) existen en el HTML o son creados dinámicamente por el propio script. |
| **Atributos `data-*` y orden DOM crítico** | ✅ Conformes | `body[data-base]`, `body[data-is-admin]`, `.kanban-col[data-status]`, `.kcard[data-id|data-responsable|data-fuero|data-usuario]` y primer `.kcard-meta-item` = `equipoNombre` intactos. |
| **Suite automatizada** | ✅ `BUILD SUCCESS` | `193` tests ejecutados, `0` fallos, `0` errores (`1` omitido). |
