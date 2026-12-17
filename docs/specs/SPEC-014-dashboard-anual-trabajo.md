# SPEC-014: Dashboard Interactivo Anual de Trabajo (por Técnico, Fuero y Usuario) y Unificación Canónica de `fmurad`

- **Estado:** IMPLEMENTADO *(BORRADOR → APROBADO → IMPLEMENTADO)*
- **Fecha:** 2026-12-17
- **Módulo afectado:** `reportes` / `tareas` (`/admin/reportes/anual` y `/api/v1/reportes/anual`)
- **ADRs relacionados:** `ADR-002`, `ADR-004`, `ADR-006`, `ADR-010`, `SPEC-006`, `SPEC-009`
- **Requiere migración Flyway:** No (cálculo y unificación canónica en capa de servicio sobre `tareas_tecnicas`, preservando los `username` históricos en MySQL para no romper filtros de la app móvil ni el historial)

---

## 1. Problema y Objetivo Funcional

- **Problema actual:**
  1. Hoy existen vistas operativas del día/semana/mes (`/admin/tareas/visor`) y conteos globales simples (`/admin/reportes`), pero **no existe un panel anual interactivo** que permita analizar todo lo trabajado durante el año (evolución mes a mes, volumen por técnico, demanda por fuero/juzgado y carga por usuario solicitante) con filtros cruzados y descarga del detalle.
  2. Aunque `SPEC-006` introdujo una heurística en `obtenerRendimientoTecnicos(...)`, el usuario **`fmurad`** aún puede aparecer separado de **`Hector Farid Murad`** (por ejemplo en períodos donde solo figura el `username` `fmurad`, en el detalle de tareas `toTareaResumenItem`, o cuando figura como solicitante/creador).
- **Objetivo:**
  1. Crear un **Dashboard Interactivo Anual de Trabajo** (`/admin/reportes/anual`) con selector de año (por defecto el año vigente + opción "Todos los años"), KPIs ejecutivos, gráfico mensual interactivo (Ene–Dic), rankings cruzados por **Técnico (responsable)**, **Fuero / Juzgado** y **Usuario Solicitante**, tabla de detalle filtrable y exportación a CSV.
  2. **Unificar de forma explícita y permanente** todas las variantes de `fmurad` (`fmurad`, `Hector Farid Murad`, `Héctor Farid Murad`, sin distinción de mayúsculas/tildes) bajo la identidad canónica **`Hector Farid Murad`** tanto en el nuevo dashboard anual como en el panel de rendimiento existente (`obtenerRendimientoTecnicos` y resúmenes de tareas), sin alterar los registros históricos de MySQL.
- **Fuera de alcance (explícito):**
  - No se modifican registros históricos en MySQL (`tareas_tecnicas.responsable` sigue guardando el `username` para compatibilidad con el flujo móvil y autenticación).
  - No se agregan librerías externas vía CDN (todo gráfico y componente interactivo funciona 100 % offline en la LAN del Centro Judicial).
  - No se realizan consultas LDAP de red al cargar el dashboard (cumplimiento estricto de `ADR-010`: solo datos persistidos en BD y caché en memoria).

---

## 2. Contratos, Reglas de Negocio y UX

### 2.1. Unificación Canónica de Identidades (`fmurad` → `Hector Farid Murad`)
- Se centraliza la resolución canónica de identidades en un helper/componente reutilizable (compartido entre el Dashboard Anual y `TareaTecnicaService.obtenerRendimientoTecnicos`):
  - **Mapa explícito de alias institucionales:** `fmurad`, `hector farid murad` (normalizado sin tildes/mayúsculas) se resuelven siempre a clave canónica `fmurad` con nombre visible **`Hector Farid Murad`**.
  - **Fuentes complementarias (sin I/O LDAP de red):**
    1. Tabla local `usuarios` (`UsuarioSistema`: `username` ↔ `nombreVisible`).
    2. Caché en memoria de Active Directory (`ActiveDirectoryDomainService.resolverNombresVisiblesCacheados(...)`).
    3. Heurística segura de inicial + apellido (`SPEC-006`) cuando no exista ambigüedad.
  - **Alcance de la unificación:** se aplica al campo **Técnico responsable** (`responsable`) y también al **Usuario solicitante** (`solicitanteUsername` / `solicitanteNombre`) para evitar duplicados entre `username` y nombre completo.
  - En los listados/resúmenes de tareas (`toTareaResumenItem` y tabla drill-down), `fmurad` siempre se muestra como **`Hector Farid Murad`**.

### 2.2. Reglas de Cálculo Anual
- **Criterio de fecha de pertenencia al año:**
  - Para tareas cerradas/canceladas: se utiliza `COALESCE(cerradoEn, creadoEn)`.
  - Para tareas abiertas (`PENDIENTE` / `EN_PROCESO`): se utiliza `creadoEn`.
- **Dimensiones y filtros cruzados (todos combinables entre sí):**
  - `anio`: entero (por defecto el año calendario actual) o `TODOS` para histórico completo.
  - `mes`: `1..12` opcional (seleccionable haciendo clic en una barra del gráfico mensual).
  - `tecnico`: clave canónica del responsable (ej. `fmurad` → muestra `Hector Farid Murad`).
  - `fuero`: etiqueta de fuero/oficina (`solicitanteFuero`, o `"Taller / Sistemas"` en alistamientos, o `"Sin fuero"`).
  - `solicitante`: clave canónica del usuario solicitante.
  - `estado`: `TODAS | CERRADA | EN_PROCESO | PENDIENTE | CANCELADA`.
  - `tipo`: `INCIDENTE | ALISTAMIENTO | ...` (opcional).
  - `q`: texto libre sobre título, equipo, observaciones o solicitante.
- **Métricas (KPIs) calculadas dinámicamente sobre el recorte activo:**
  - Total de tareas del período.
  - Resueltas (`CERRADA`) y % de resolución.
  - Pendientes activas (`PENDIENTE` + `EN_PROCESO`).
  - Canceladas (`CANCELADA`).
  - Tiempo promedio de resolución (en horas/días hábiles simples entre `creadoEn` y `cerradoEn`, solo sobre cerradas con ambas fechas válidas).
  - Promedio mensual de tareas.

### 2.3. Diseño Visual / UX
- Sigue el sistema visual institucional (`SPEC-002` / `SPEC-009` en `admin.css`), compatible con **Tema Claro** y **Tema Nocturno** (`data-theme="dark"`), en **modo pantalla completa (100 % del ancho del viewport, sin barra lateral fija ni tope de `max-width`)** con cabecera fija compacta (accesos rápidos a `Panel General`, `Visor de Tareas`, `Reportes`, selector de tema y botón `⛶ Pantalla completa` usando Fullscreen API del navegador).
- **Estructura de la vista (`/admin/reportes/anual`):**
  1. **Barra de filtros superior:** selector de Año, selector de Técnico, selector de Fuero, buscador de Usuario Solicitante, selector de Estado, chips de filtros activos y botón `Limpiar filtros` + botón `Exportar CSV`.
  2. **Fila de KPIs:** tarjetas compactas con totales y porcentajes del recorte actual.
  3. **Evolución Mensual (Ene–Dic):** gráfico de barras interactivo SVG/CSS (offline, sin CDN) con barras apiladas/comparativas (Resueltas vs. Abiertas/Otras), tooltip al pasar el cursor y clic en cada mes para filtrar/desfiltrar.
  4. **Panel de Rankings Interactivos (3 columnas o pestañas responsivas):**
     - **Por Técnico (Responsable)** — barras proporcionales con cantidad y % (con `Hector Farid Murad` unificado). Clic filtra el dashboard por ese técnico.
     - **Por Fuero / Juzgado** — barras proporcionales con cantidad y %. Clic filtra por ese fuero.
     - **Por Usuario Solicitante** — buscador interno + barras proporcionales con cantidad y %. Clic filtra por ese usuario.
  5. **Distribución complementaria:** desglose compacto por **Tipo de tarea** y **Prioridad**.
  6. **Tabla de Detalle (Drill-down):** listado de las tareas que cumplen los filtros activos (ID, Fecha, Título, Técnico, Solicitante, Fuero, Equipo, Tipo, Estado) con paginación en cliente.
- **Navegación:**
  - Nuevo enlace en el sidebar (`admin/nav.html`, sección *Operaciones*): **Dashboard Anual** (`DA`).
  - Acceso directo desde `/admin/reportes` y desde `/admin/tareas/visor`.

### 2.4. API / Controladores
- `GET /admin/reportes/anual` — Vista Thymeleaf del Dashboard Interactivo Anual.
- `GET /api/v1/reportes/anual` — Devuelve JSON estructurado con:
  - `aniosDisponibles`, `anioSeleccionado`
  - `kpis` (`total`, `cerradas`, `pendientes`, `enProceso`, `canceladas`, `porcentajeResolucion`, `promedioMensual`, `tiempoPromedioHoras`)
  - `porMes` (12 entradas Ene–Dic con `mes`, `etiqueta`, `total`, `cerradas`, `abiertas`, `canceladas`)
  - `porTecnico` (lista ordenada con `clave`, `nombreVisible`, `total`, `cerradas`, `pendientes`, `porcentaje`)
  - `porFuero` (lista ordenada con `etiqueta`, `total`, `cerradas`, `pendientes`, `porcentaje`)
  - `porSolicitante` (lista ordenada con `clave`, `nombreVisible`, `fuero`, `total`, `cerradas`, `pendientes`, `porcentaje`)
  - `porTipo` y `porPrioridad`
  - `tareas` (detalle filtrado para la tabla drill-down)
- `GET /api/v1/reportes/anual.csv` — Exporta en CSV UTF-8 (con BOM para Excel) el detalle filtrado actual, usando los nombres ya unificados (`Hector Farid Murad`).

### 2.5. Seguridad y Roles
- Acceso a la vista `/admin/reportes/anual` y a `GET /api/v1/reportes/anual`: usuarios autenticados con permiso `REPORTES:VER` **o** `TAREAS:VER`.
- Acceso a `GET /api/v1/reportes/anual.csv`: usuarios con permiso `REPORTES:EXPORTAR` **o** `TAREAS:VER`.
- Usuarios sin esos permisos reciben `403 Forbidden`.

---

## 3. Archivos a Crear / Modificar

- `src/main/java/ar/gov/justiciajujuy/sanpedro/inventario/tareas/IdentidadTecnicoResolver.java` *(nuevo)* — Resolución y unificación canónica de identidades (incluyendo alias explícito `fmurad` → `Hector Farid Murad`, BD local, caché AD y heurística `SPEC-006`).
- `src/main/java/ar/gov/justiciajujuy/sanpedro/inventario/tareas/TareaTecnicaService.java` — Reutilizar `IdentidadTecnicoResolver` en `obtenerRendimientoTecnicos(...)` y `toTareaResumenItem(...)` para garantizar consistencia total.
- `src/main/java/ar/gov/justiciajujuy/sanpedro/inventario/tareas/TareaTecnicaRepository.java` — Agregar consulta de lectura masiva con `LEFT JOIN FETCH t.equipo` para el cálculo anual sin N+1.
- `src/main/java/ar/gov/justiciajujuy/sanpedro/inventario/reportes/DashboardAnualService.java` *(nuevo)* — Agregaciones anuales, filtros cruzados (año, mes, técnico, fuero, solicitante, estado, tipo, texto) y generación CSV.
- `src/main/java/ar/gov/justiciajujuy/sanpedro/inventario/web/DashboardAnualController.java` *(nuevo)* — Controlador MVC (`/admin/reportes/anual`) y API REST (`/api/v1/reportes/anual`, `/api/v1/reportes/anual.csv`).
- `src/main/resources/templates/admin/dashboard-anual.html` *(nuevo)* — Vista interactiva del Dashboard Anual con tema claro/nocturno.
- `src/main/resources/static/js/dashboard-anual.js` *(nuevo)* — Lógica interactiva de filtros cruzados, gráfico mensual SVG, rankings clicables y tabla drill-down.
- `src/main/resources/templates/admin/nav.html` — Agregar acceso **Dashboard Anual** en el sidebar.
- `src/main/resources/templates/admin/reportes.html` — Agregar acceso rápido al Dashboard Anual.
- `src/test/java/ar/gov/justiciajujuy/sanpedro/inventario/reportes/DashboardAnualServiceTest.java` *(nuevo)* — Pruebas unitarias de agregación anual, filtros cruzados y unificación `fmurad` → `Hector Farid Murad`.
- `src/test/java/ar/gov/justiciajujuy/sanpedro/inventario/web/DashboardAnualControllerTests.java` *(nuevo)* — Pruebas de integración MVC/REST y permisos.

---

## 4. Criterios de Aceptación y Verificación

- [x] `fmurad` y `Hector Farid Murad` (con o sin tildes/mayúsculas) se unifican siempre en una única entidad **`Hector Farid Murad`** tanto en el Dashboard Anual (gráficos, rankings, tabla y CSV) como en el panel de Rendimiento del Visor, incluso si en un período solo existe `fmurad`.
- [x] El Dashboard Anual muestra todo lo trabajado en el año seleccionado (y permite cambiar de año o ver histórico completo) con KPIs, evolución mensual Ene–Dic, ranking por Técnico, por Fuero y por Usuario Solicitante.
- [x] Al hacer clic en cualquier mes, técnico, fuero o usuario solicitante, todos los demás bloques y la tabla de detalle se actualizan de forma cruzada e inmediata.
- [x] Permite exportar el recorte filtrado a CSV con nombres unificados.
- [x] No ejecuta llamadas LDAP de red al cargar el dashboard (`ADR-010`).
- [x] Funciona correctamente en modo pantalla completa (100 % ancho + botón Fullscreen), en tema claro y tema nocturno (`data-theme="dark"`), y sin dependencias CDN externas.
- [x] Respeta permisos (`REPORTES:VER` / `TAREAS:VER`) y no rompe flujos existentes.
- [x] `sh ./mvnw --batch-mode test` finaliza en `BUILD SUCCESS` (201 tests ejecutados, 0 fallos).
