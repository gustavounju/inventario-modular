# SPEC-004: Compactación de Cabecera del Visor de Tareas (`/admin/tareas/visor`)

- **Estado:** IMPLEMENTADO *(Paso 4 SDD - Validado)*
- **Fecha:** 2026-12-03
- **Módulo afectado:** `tareas` (`/admin/tareas/visor`)
- **ADRs / Docs relacionados:** `SPEC-002`, `docs/inventario-modular/modulo-tareas-tecnicas.md`
- **Requiere migración Flyway:** No (cambio 100 % en vista HTML y CSS del Visor)

---

## 1. Problema y Objetivo Funcional

- **Problema actual:**
  En `/admin/tareas/visor`, antes de llegar al tablero Kanban de tareas (`NUEVAS`, `EN PROCESO`, `TERMINADAS`, `CANCELADAS`) se apilan casi `500px` de controles:
  1. Un espacio vacío superior de `~70px` heredado de la cabecera antigua anterior a `SPEC-002`.
  2. Botones duplicados entre la cabecera azul y las barras inferiores (`Panel general`, `Plano de IPs`, `Salir`).
  3. Dos filas separadas de píldoras de estado y 8 botones de herramientas.
  4. El panel completo de **Rendimiento Técnico** (`~230px` de alto) siempre desplegado arriba del tablero.
  Como resultado, el tablero Kanban queda empujado al borde inferior de la pantalla.
- **Objetivo:**
  Subir el tablero Kanban a la parte superior de la pantalla (**ganando ~360–380px de altura visible inmediata**) consolidando los controles en **una única barra compacta** y convirtiendo **Rendimiento Técnico** en un panel desplegable (plegado por defecto), **sin eliminar ninguna funcionalidad ni botón existente**.
- **Fuera de alcance (explícito):**
  - No se modifica la lógica Java de tareas, SSE en vivo (`visor-live.js`), Drag & Drop (`visor-dnd.js`), barra electoral (`electoral-bar.js`) ni permisos.
  - No se modifican las tarjetas Kanban ni los modales de creación/edición/filtros.

---

## 2. Contratos de Diseño Visual y UX

1. **Corrección del espacio superior:**
   - Ajustar el `padding-top` de `.kanban-shell` en `visor-kanban.css` para alinearse con la nueva cabecera compacta de `58px` de `SPEC-002` (eliminando la franja vacía).
2. **Eliminación de duplicados en la barra del Visor:**
   - `Panel general`, `Plano de IPs` y `Salir` ya viven en la cabecera azul superior (`<header class="judicial-global-header">`); se eliminan sus copias redundantes de las barras internas (se mantiene un chip compacto con `@usuario` si está logueado).
3. **Barra Única de Control del Visor (1 sola línea):**
   - **Izquierda:** `888 TAREAS` · `📱 APK` · `🏛️ Modo Producción` · `☑ En vivo`.
   - **Derecha:**
     - `🔍 Filtros` (mantiene indicador de filtro activo)
     - `📞 Llamadas` (acceso directo a Llamadas Recientes)
     - `📊 Rendimiento` (botón toggle que despliega/oculta el panel de Rendimiento Técnico)
     - `⚙️ Herramientas ▾` (menú desplegable limpio con: `🔄 Sincronizar AD`, `⚡ Vincular PCs por Solicitante`, `🚨 Modo Pánico`)
     - `➕ Nueva Tarea` (botón primario destacado)
4. **Panel de Rendimiento Técnico desplegable (plegado por defecto):**
   - Al entrar al Visor, `#electoral-tracker-card` inicia oculto/plegado para que el tablero Kanban aparezca de inmediato arriba.
   - Al hacer clic en `📊 Rendimiento`, se despliega intacto (con sus filtros `Hoy / Esta Semana / Este Mes / Histórico` y barra interactiva) y recuerda la preferencia en `localStorage`.

---

## 3. Archivos a Crear / Modificar

- `src/main/resources/templates/admin/tareas-visor.html` — Unificar la barra superior en 1 sola línea, agrupar herramientas secundarias en menú `⚙️ Herramientas ▾` y agregar botón toggle `📊 Rendimiento`.
- `src/main/resources/static/css/visor-kanban.css` — Ajustar `padding-top` de `.kanban-shell` para la cabecera de `58px`, estilos de la barra única y del menú desplegable `⚙️ Herramientas ▾`.

---

## 4. Criterios de Aceptación y Verificación

- [ ] Al abrir `/admin/tareas/visor`, las 4 columnas Kanban (`NUEVAS`, `EN PROCESO`, `TERMINADAS`, `CANCELADAS`) se ven inmediatamente en la parte superior de la pantalla sin scroll.
- [ ] Todos los botones y herramientas siguen disponibles (`Filtros`, `Llamadas Recientes`, `Rendimiento Técnico`, `Sincronizar AD`, `Vincular PCs`, `Modo Pánico`, `Nueva Tarea`).
- [ ] El panel de Rendimiento Técnico se despliega y pliega limpiamente con 1 clic en `📊 Rendimiento` y `electoral-bar.js` sigue funcionando sin errores.
- [ ] `visor-live.js` (En vivo / APK) y `visor-dnd.js` siguen operando normalmente.
- [ ] `sh ./mvnw --batch-mode test` finaliza en `BUILD SUCCESS`.
