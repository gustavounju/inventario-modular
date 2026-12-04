# SPEC-011: Alineación Visual Institucional de Acceso y Web Móvil LAN (`/login`, `/403`, `/movil/*`)

- **Estado:** IMPLEMENTADO *(Paso 4 SDD - Validado)*
- **Fecha:** 2026-12-03
- **Módulo afectado:** `ui-global` / `movil` (`/login`, `/403`, `/movil/login`, `/movil/tareas`, `/movil/equipos`, `/movil/stock`)
- **ADRs relacionados:** `ADR-004`, `ADR-007`, `SPEC-009`
- **Requiere migración Flyway:** No (cambio 100 % en capa CSS)

---

## 1. Problema y Objetivo Funcional

- **Problema actual:** `movil.css` conserva el esquema visual celeste antiguo (`#dceef7`, `#006f99`, bordes rectos `border-radius: 0` en todos los controles), desalineado con la nueva identidad institucional de alto contraste (`#0f172a`, `#014760`, `#38bdf8`, `#10b981`) aplicada en escritorio (`SPEC-009` y Visor). Asimismo, los paneles de acceso (`/login` y `/403`) pueden ganar mayor claridad y jerarquía visual.
- **Objetivo:** Llevar la paleta institucional de alto contraste, tipografía `Plus Jakarta Sans` + `Inter` y controles táctiles modernos (`min-height: 44px`, radios disciplinados `8px`, estados vacíos cuidados y foco visible `#38bdf8`) a `movil.css` y a `.login-panel` en `admin.css`, sin tocar ningún flujo de autenticación ni script móvil.
- **Fuera de alcance (explícito):**
  - No se modifican controladores, endpoints `/api/v1/movil/*`, formularios de login ni JS de escaneo/polling móvil.
  - No se altera la APK Android nativa.

---

## 2. Contratos, Reglas de Negocio y UX

- **Web Móvil LAN (`movil.css`):**
  - Cabecera `.mobile-header` en degradado institucional `#0f172a → #014760` con íconos legibles y foco `#38bdf8`.
  - Lienzo limpio `#f3f6fa`, tarjetas/diálogos blancos `#ffffff` con bordes `rgba(15, 23, 42, 0.12)` y radios `8px–10px`.
  - Métricas (`.metrics`) con acentos ámbar `#d97706`, cian `#014760` y esmeralda `#10b981`, con `tabular-nums`.
  - Badges de estado (`.badge`, `.badge.progress`, `.badge.done`, `.badge.cancelled`) y panel APK (`.apk-install-panel`) de alto contraste.
  - Botones táctiles cómodos (`min-height: 44px`), primario `#014760` → `#0f172a`, inputs con foco `#38bdf8`, y estado vacío `.empty` con borde discontinuo.
- **Acceso (`/login` y `/403`):**
  - `.status-panel.login-panel` con borde superior institucional `#014760`, radio `12px`, sombra sobria y jerarquía clara para alertas de error/éxito y bloqueo.

---

## 3. Archivos a Crear / Modificar

- `src/main/resources/static/css/movil.css` — Modernización institucional de alto contraste manteniendo todas las clases, IDs y targets táctiles.
- `src/main/resources/static/css/admin.css` — Refinamiento puntual de `.status-panel.login-panel` (heredado por `login.html` y `error/403.html`).
- `docs/specs/SPEC-011-alineacion-visual-acceso-y-movil.md` — Esta especificación.
- `docs/specs/README.md` — Registro de `SPEC-011`.

---

## 4. Criterios de Aceptación y Verificación

- [x] `/movil/login`, `/movil/tareas`, `/movil/equipos` y `/movil/stock` presentan la paleta `#0f172a` / `#014760` / `#38bdf8` / `#10b981` con botones táctiles >= 44px y sin desborde horizontal.
- [x] `/login` y `/403` presentan tarjeta institucional limpia manteniendo intactos el formulario CSRF, descarga de APK y copia del script PowerShell.
- [x] `.\mvnw.cmd --batch-mode test` finaliza en `BUILD SUCCESS`.
