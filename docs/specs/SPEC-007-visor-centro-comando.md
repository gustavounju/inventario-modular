# SPEC-007: Nuevo Estilo "Centro de Comando / Bandeja Operativa" para Visor de Tareas (`/admin/tareas/visor`)

- **Estado:** IMPLEMENTADO *(Aprobado por el usuario y verificado con tests `*Tarea*`: 43/43 OK)*
- **Fecha:** 2026-12-03
- **Módulo afectado:** `tareas` (`/admin/tareas/visor`)
- **ADRs / Docs relacionados:** `docs/arquitectura_visual.md`, `SPEC-002`, `SPEC-004`, `SPEC-005`
- **Requiere migración Flyway:** No (cambio 100 % en capa visual/frontend conservando los endpoints existentes)

---

## 1. Problema y Objetivo Funcional

- **Problema actual:**
  El tablero Kanban clásico de 4 columnas iguales desperdicia gran parte del ancho en columnas vacías (por ejemplo, `Nuevas: 0` y `Canceladas: 0`), y comprime el texto de cada tarea dentro de tarjetas angostas que obligan a abrir múltiples modales para leer comentarios o cambiar estados.
- **Objetivo:**
  Introducir un **estilo visual completamente distinto** —**Centro de Comando / Bandeja Operativa (Maestro-Detalle estilo Linear / ServiceDesk)**— manteniendo intacta la **paleta institucional del Poder Judicial de Jujuy** (`#006f99`, `#005777`, `#014760`, `#dceef7`, `#ffffff`, `#c5142d`).
- **Fuera de alcance (explícito):**
  - No se cambian rutas backend, permisos, base de datos ni la APK móvil.
  - Se conserva el polling en vivo (`visor-live.js`), filtros, llamadas recientes, herramientas AD/conciliación y el panel de Rendimiento (`SPEC-005`/`SPEC-006`).

---

## 2. Diseño Propuesto (Vista Previa HTML)

- **Mockup interactivo:** `output/mockups-diseno/spec-007-visor-centro-comando.html`
- **Estructura en 2 columnas asimétricas (62% / 38%):**
  1. **Izquierda — Bandeja Operativa con Pestañas:** Pestañas limpias por estado (`Activas`, `Nuevas`, `En Proceso`, `Terminadas`, `Canceladas`) + filas horizontales amplias con indicador vertical de prioridad, `#ID`, título, solicitante, fuero, PC, técnico asignado (avatar de iniciales) y antigüedad.
  2. **Derecha — Panel Inspector en Vivo:** Al hacer clic en cualquier fila, muestra a la derecha el detalle completo, equipo vinculado, historial de comentarios con respuesta rápida y botones directos de acción (`Tomar`, `Finalizar`, `Reasignar`, `Cancelar`) sin abrir modales innecesarios.
- **Opción de convivencia:** Posibilidad de alternar con 1 clic si alguien prefiere ver el tablero clásico, o dejar el nuevo estilo como vista principal.

---

## 3. Archivos a Crear / Modificar (tras aprobación)

- `src/main/resources/templates/admin/tareas-visor.html`
- `src/main/resources/static/css/visor-kanban.css`
- `src/main/resources/static/js/visor-live.js` (para mantener sincronizada la bandeja y el inspector en vivo)

---

## 4. Criterios de Aceptación y Verificación

- [ ] Diseño aprobado visualmente en la vista previa HTML `output/mockups-diseno/spec-007-visor-centro-comando.html`.
- [ ] Conserva exactamente los colores institucionales y líneas delicadas (`SPEC-002`).
- [ ] Permite ver todas las tareas sin desperdiciar espacio en columnas vacías y gestionar detalle/comentarios desde el panel derecho.
- [ ] `sh ./mvnw --batch-mode test` finaliza en `BUILD SUCCESS`.
