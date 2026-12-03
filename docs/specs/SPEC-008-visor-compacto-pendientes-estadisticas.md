# SPEC-008: Visor Compacto Enfocado en Pendientes de Hoy y Consulta/Estadísticas por Usuario (`/admin/tareas/visor`)

- **Estado:** IMPLEMENTADO *(Aprobado por el usuario y verificado con tests `*Tarea*`: 43/43 OK)*
- **Fecha:** 2026-12-03
- **Módulo afectado:** `tareas` (`/admin/tareas/visor`)
- **ADRs / Docs relacionados:** `docs/arquitectura_visual.md`, `SPEC-002`, `SPEC-004`, `SPEC-005`, `SPEC-006`, `SPEC-007`
- **Requiere migración Flyway:** No (capa visual/frontend 100 % compatible con el backend existente)

---

## 1. Problema y Objetivo Funcional

- **Problema:**
  El diseño anterior de 2 columnas con tarjetas/panel lateral usaba tipografía demasiado grande y dificultaba ver de un solo vistazo todas las **tareas pendientes de hoy** y consultar rápidamente las **tareas y estadísticas por usuario (solicitante) o técnico**.
- **Objetivo:**
  Reemplazar la vista principal de `/admin/tareas/visor` por un **Visor Operativo Compacto** (`12px`–`12.5px`) que preserve la paleta institucional del Poder Judicial de Jujuy (`#006f99`, `#005777`, `#014760`, `#dceef7`, `#ffffff`, `#c5142d`) y ofrezca:
  1. **Visibilidad inmediata de Pendientes de Hoy** (`Nuevas` sin asignar + `En Proceso`) en tabla compacta de ancho completo con acciones en 1 clic (`▶ Tomar`, `✓ Cerrar`, `💬`, `📦`, `⏏`) y fila desplegable inline para detalle/comentario/cierre.
  2. **Consulta y Estadísticas en vivo por Usuario o Técnico:** desplegable `👤 Consultar por Usuario o Técnico`, clic directo en cualquier nombre de la tabla y panel desplegable `📊 Ranking Usuarios / Técnicos` con métricas compactas (`Total`, `Pendientes`, `Terminadas`, `% del total`).
  3. **Bloques secundarios plegables** para `🟢 Terminadas` (y `⚫ Canceladas` si existen), evitando ruido visual cuando el foco es resolver lo pendiente.
  4. **Convivencia 100 % compatible:** mantiene `#kanban-board` como fuente viva de datos (`visor-live.js`, `electoral-bar.js`, CSRF) y conserva el botón para alternar a `📋 Vista Kanban` cuando se requiera.
