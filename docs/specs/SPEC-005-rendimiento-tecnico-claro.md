# SPEC-005: Rediseño Claro del Panel de Rendimiento Técnico (`/admin/tareas/visor`)

- **Estado:** IMPLEMENTADO *(Paso 4 SDD - Validado)*
- **Fecha:** 2026-12-03
- **Módulo afectado:** `tareas` (`/admin/tareas/visor`)
- **ADRs / Docs relacionados:** `SPEC-002`, `SPEC-004`
- **Requiere migración Flyway:** No (consume la misma API `/api/v1/tareas/estadisticas-rendimiento`)

---

## 1. Problema y Objetivo Funcional

- **Problema actual:**
  El panel **Rendimiento Técnico** usa un formato tipo "boca de urna electoral" (`Sin tareas cerradas 0` | `0 ▼` | `0 Equipo técnico` + una barra gris gigante + `3 por asignar / pendientes` repetido abajo como `Activas / Pendientes: 3`). Esto resulta confuso para el taller, especialmente cuando no hay tareas cerradas en el día o cuando las tareas activas están en proceso y no "sin asignar".
- **Objetivo:**
  Reemplazar el marcador electoral por un **Resumen Operativo de Taller claro y directo** que en 1 segundo responda exactamente:
  1. Cuántas tareas se **Resolvieron** en el período (`Hoy`, `Esta Semana`, `Este Mes`, `Histórico`).
  2. Cuántas tareas están **En Proceso** ahora mismo.
  3. Cuántas tareas están **Nuevas / Sin Asignar**.
  4. Cuántas ingresó **Mesa de Entrada / Telefonista**.
  5. **Detalle por Técnico:** Lista limpia (nombre, cantidad resuelta y % del período) cuando haya tareas resueltas, o un aviso claro de 1 línea si aún no se cerraron tareas en ese rango.
- **Fuera de alcance (explícito):**
  - No se modifica el backend Java ni el contrato JSON de `/api/v1/tareas/estadisticas-rendimiento`.
  - Se conservan los botones de rango (`Hoy`, `Esta Semana`, `Este Mes`, `Histórico`) y la capacidad de filtrar el tablero al hacer clic en un técnico o en las tareas activas.

---

## 2. Contratos de Diseño Visual y UX

1. **Cabecera limpia:**
   - Título `📊 Rendimiento del Taller` + subtítulo corto + selector de período (`Hoy | Esta Semana | Este Mes | Histórico`).
2. **Fila de 4 Indicadores Claros (sin números sueltos ni flechas confusas):**
   - **🟢 Resueltas (`totalRealizadas`):** Cantidad cerrada en el período elegido.
   - **🔵 En Proceso (`pendientesDetalle.enProceso`):** Tareas actualmente siendo trabajadas.
   - **🟠 Sin Asignar (`pendientesDetalle.sinAsignar`):** Tareas nuevas pendientes de tomar.
   - **🎧 Mesa de Entrada (`telefonista`):** Nombre de la telefonista + `Período / Hoy / Histórico`.
3. **Bloque "Resueltas por Técnico":**
   - Si `tecnicos.length === 0`: muestra una sola línea discreta (*"Sin tareas resueltas en este período — pruebe Esta Semana o Este Mes"*).
   - Si hay técnicos con tareas resueltas: muestra tarjetas/píldoras ordenadas con una micro-barra de progreso clara, nombre del técnico, cantidad (`12 resueltas`) y porcentaje (`48%`), clicables para filtrar/inspeccionar sus tareas igual que antes.

---

## 3. Archivos a Crear / Modificar

- `src/main/resources/templates/admin/tareas-visor.html` — Reemplazar la estructura HTML del marcador electoral en `#electoral-tracker-card` por los 4 KPIs claros + bloque "Resueltas por Técnico".
- `src/main/resources/static/js/electoral-bar.js` — Actualizar `renderizarWidget(data)` para poblar los 4 KPIs y el listado claro por técnico manteniendo el filtrado al hacer clic.
- `src/main/resources/static/css/visor-kanban.css` — Estilos limpios y sobrios para la grilla de 4 KPIs y el desglose por técnico (compatible con tema claro y nocturno).

---

## 4. Criterios de Aceptación y Verificación

- [ ] Al desplegar `📊 Rendimiento`, se distinguen de inmediato: **Resueltas**, **En Proceso**, **Sin Asignar** y **Mesa de Entrada** sin datos duplicados ni confusos.
- [ ] Al cambiar entre `Hoy`, `Esta Semana`, `Este Mes` y `Histórico`, los 4 indicadores y el desglose por técnico se actualizan en vivo sin errores de consola.
- [ ] Cuando hay `0` tareas cerradas hoy, no muestra "Sin tareas cerradas 0 — 0 ▼ — 0 Equipo técnico" ni una barra gris gigante vacía.
- [ ] Hacer clic sobre un técnico sigue filtrando/mostrando sus tareas correctamente.
- [ ] `sh ./mvnw --batch-mode test` finaliza en `BUILD SUCCESS`.
