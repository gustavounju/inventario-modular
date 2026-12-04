# SPEC-009: Sistema Visual Institucional Global de Alto Contraste (`/admin/*`)

- **Estado:** IMPLEMENTADO *(Paso 4 SDD - Validado)*
- **Fecha:** 2026-12-03
- **Módulo afectado:** `ui-global` (todas las vistas que consumen `admin.css`)
- **ADRs relacionados:** `ADR-002`, `ADR-009`, `SPEC-002`, `docs/visor-tareas-ui-spec.md`
- **Requiere migración Flyway:** No (cambio 100 % en capa de presentación CSS)

---

## 1. Problema y Objetivo Funcional

- **Problema actual:** Tras el rediseño de alto contraste aplicado al Visor de Tareas (`visor-kanban.css` / `docs/visor-tareas-ui-spec.md`), el resto de los módulos administrativos (`/admin`, `/admin/stock`, `/admin/actas`, `/admin/auditoria`, `/admin/ubicaciones`, `/admin/reportes`, `/admin/red-ips`, `/admin/usuarios`, `/admin/tareas`, `/admin/sistema/*`, `/login`) aún utilizan la paleta celeste/teal anterior de `SPEC-002` (`#006f99` / `#dceef7` / `#092f40`), generando inconsistencia visual entre pantallas y algunos problemas de contraste en badges claros/oscuros.
- **Objetivo:** Unificar el lenguaje visual de todo el servidor **Inventario Modular** bajo la misma paleta institucional moderna de alto contraste del Visor:
  - Azul marino oscuro `#0f172a` (ancla de contraste, encabezados, textos primarios y superficies oscuras).
  - Cian institucional `#014760` y acento celeste luminoso `#38bdf8` (acciones primarias, estados activos, enlaces, foco de teclado).
  - Verde esmeralda `#10b981` (estados resueltos, autorizados, sincronizados y confirmaciones positivas).
  - Tipografía unificada `Plus Jakarta Sans` + `Inter` con `tabular-nums` en métricas y contadores.
- **Fuera de alcance (explícito):**
  - No se modifican controladores Java, rutas, servicios ni migraciones Flyway.
  - No se modifican atributos Thymeleaf (`th:*`), IDs ni clases gancho de scripts JS.
  - No se modifican plantillas de impresión PDF (`templates/pdf/*.html`).
  - Los ajustes específicos de `plano-equipos.css` (`SPEC-010`) y `movil.css` (`SPEC-011`) se abordan en specs posteriores.

---

## 2. Contratos, Reglas de Negocio y UX

- **Tokens globales (`admin.css`):**
  - **Tema Claro (default `:root` / `:root[data-theme="light"]`):** canvas `#f3f6fa`, sidebar `#ffffff`, cards `#ffffff`, superficies secundarias `#f8fafc`, bordes finos `rgba(15, 23, 42, 0.11)`, texto primario `#0f172a`, secundario `#334155`, atenuado `#64748b`, primario `#014760`, hover `#0f172a`.
  - **Tema Oscuro (`:root[data-theme="dark"]`):** canvas `#090f1c`, sidebar `#0c1426`, cards `#0f172a`, superficies secundarias `#152036`, bordes `rgba(148, 163, 184, 0.18)`, texto primario `#f8fafc`, secundario `#cbd5e1`, atenuado `#94a3b8`, acento `#38bdf8`.
- **Componentes unificados globalmente:**
  - **Cabecera global (`.judicial-global-header`):** degradado `#0f172a → #014760` con línea activa `#38bdf8` en navegación.
  - **Barra lateral (`.app-sidebar`):** fondo limpio, enlaces con hover sutil, estado activo en `#0f172a` (claro) / `#014760` con borde `#38bdf8` (oscuro) y badges `.sidebar-icon` legibles.
  - **Tarjetas, métricas y paneles (`.metric-card`, `.module-card`, `.status-panel`, `.responsive-table`, `.section-header`):** bordes nítidos de `1px`, radios disciplinados (`10px`), acento superior semántico (`#014760`, `#10b981`, `#d97706`).
  - **Tablas, formularios y botones:** cabeceras limpias, filas hover suaves, inputs con anillo de foco `#38bdf8`, botones primarios `#014760` → `#0f172a` y secundarios con borde definido.
  - **Badges y estados vacíos (`.badge`, `.status-badge`, `.authorization-badge`, `.empty-state`):** corrección de contraste en modo claro/oscuro (esmeralda `#047857` en claro / `#34d399` en oscuro) y estados vacíos con recuadro discontinuo limpio.
  - **Accesibilidad y responsive:** `overflow-x: clip`, `:focus-visible` con `#38bdf8` y respeto por `prefers-reduced-motion: reduce`.

---

## 3. Archivos a Crear / Modificar

- `src/main/resources/static/css/admin.css` — Carga de `Plus Jakarta Sans` + `Inter` y capa global `SPEC-009` de tokens y componentes institucionales.
- `docs/specs/SPEC-009-sistema-visual-institucional-global.md` — Esta especificación.
- `docs/specs/README.md` — Registro de `SPEC-009` en el índice de especificaciones.

---

## 4. Criterios de Aceptación y Verificación

- [x] Todas las vistas `/admin/*` y `/login` heredan automáticamente la paleta `#0f172a`, `#014760`, `#38bdf8`, `#10b981` y la tipografía `Plus Jakarta Sans` + `Inter`.
- [x] Funciona correctamente en tema claro (por defecto) y tema nocturno (`data-theme="dark"`), sin texto lavado en badges.
- [x] No se rompe el Visor de Tareas (`/admin/tareas/visor`) ni el Plano de Equipos (`/admin/equipos`).
- [x] No se modifican controladores Java, rutas, bindings Thymeleaf ni `templates/pdf/*.html`.
- [x] `.\mvnw.cmd --batch-mode test` finaliza en `BUILD SUCCESS`.
