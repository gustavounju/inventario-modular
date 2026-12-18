# SPEC-016: Resolución Automática de Fuero en Tareas Vinculadas y Dashboard Anual

- **Estado:** IMPLEMENTADO *(BORRADOR → APROBADO → IMPLEMENTADO)*
- **Fecha:** 2026-12-18
- **Módulo afectado:** `tareas` / `reportes` / `db`
- **ADRs relacionados:** `ADR-004`, `ADR-010`, `SPEC-014`, `SPEC-015`
- **Requiere migración Flyway:** Sí — nueva migración idempotente `V37__completar_fuero_tareas_desde_equipos.sql` (sin modificar `V1..V36` existentes), registrada en `spring.sql.init.schema-locations` de `local`, `prod`, `casa` y `trabajo`.

---

## 1. Problema y Objetivo Funcional

- **Problema actual:**
  1. Al vincular tareas genéricas con el equipo real del usuario (`TareaConciliacionService.aplicar`), se reasigna `tarea.equipo` pero **no se actualiza `tarea.solicitante_fuero`**, dejando la tarea congelada como `"Sin fuero informado"` aunque el equipo vinculado tenga fuero cargado.
  2. En el Dashboard Anual (`DashboardAnualService.resolverFuero`) y en el Visor (`TareaTecnicaService.resolverEtiquetaFuero`), el texto literal `"Sin fuero informado"` se trata como un valor presente y no dispara fallback al fuero del equipo vinculado, al caché de AD ni al fuero ya conocido del mismo solicitante.
- **Objetivo:**
  1. Completar en base de datos (`V37`) el `solicitante_fuero` de todas las tareas ya vinculadas a equipos que poseen fuero real.
  2. Actualizar `TareaConciliacionService` para que futuras vinculaciones copien automáticamente `equipo.fuero` a `tarea.solicitanteFuero` cuando falte.
  3. Mejorar `DashboardAnualService` y `TareaTecnicaService` para resolver automáticamente el fuero real (sin llamadas LDAP de red, respetando `ADR-010`) usando: equipo vinculado → caché AD → tabla `usuarios` → fuero conocido del mismo solicitante en otras tareas → `Taller / Sistemas` (en alistamientos) → `Sin fuero informado`.
- **Fuera de alcance (explícito):**
  - No se realizan consultas LDAP sincrónicas masivas (cumplimiento estricto de `ADR-010`).
  - No se modifican migraciones `V1..V36`.

---

## 2. Contratos y Reglas de Negocio

1. **Definición de fuero faltante:** nulo, vacío, `"Sin fuero informado"` o `"Sin fuero"` (case-insensitive).
2. **Prioridad de resolución en `DashboardAnualService` (sin I/O LDAP de red):**
   1. `tarea.solicitanteFuero` (si es válido).
   2. `tarea.equipo.fuero` (si el equipo no es nulo y su fuero es válido).
   3. `activeDirectoryDomainService.obtenerFueroDeUsuarioEnCache(solicitanteUsername)` (solo memoria).
   4. `UsuarioSistema.fuero` (si existe en `usuarios` para esa clave canónica).
   5. Fuero válido más reciente conocido para esa misma clave canónica de solicitante en otra tarea del historial.
   6. Si `tipo == ALISTAMIENTO` → `"Taller / Sistemas"`.
   7. En último caso → `"Sin fuero informado"`.
3. **Conciliación (`TareaConciliacionService.aplicar`):** al reasignar `nuevoEquipo`, invoca `tarea.completarFueroSiFalta(nuevoEquipo.getFuero())`.
4. **Migración `V37__completar_fuero_tareas_desde_equipos.sql`:** actualiza `tareas_tecnicas.solicitante_fuero` desde `equipos.fuero` (compatibilidad MySQL + H2 vía subconsulta estándar) cuando la tarea tiene fuero faltante y el equipo vinculado tiene fuero real.

---

## 3. Archivos a Crear / Modificar

- `src/main/resources/db/migration/V37__completar_fuero_tareas_desde_equipos.sql` *(nuevo)* — Migración SQL idempotente.
- `src/main/resources/application-{local,prod,casa,trabajo}.properties` — Registrar `V37` en `spring.sql.init.schema-locations`.
- `src/main/java/ar/gov/justiciajujuy/sanpedro/inventario/tareas/TareaTecnica.java` — Método `completarFueroSiFalta(String)`.
- `src/main/java/ar/gov/justiciajujuy/sanpedro/inventario/tareas/TareaConciliacionService.java` — Completar fuero al vincular equipo.
- `src/main/java/ar/gov/justiciajujuy/sanpedro/inventario/reportes/DashboardAnualService.java` — Resolución encadenada de fuero sin LDAP de red.
- `src/main/java/ar/gov/justiciajujuy/sanpedro/inventario/tareas/TareaTecnicaService.java` — Fallback a equipo vinculado y caché AD en `resolverEtiquetaFuero(...)`.
- `src/test/java/ar/gov/justiciajujuy/sanpedro/inventario/reportes/DashboardAnualServiceTest.java` — Pruebas de resolución desde equipo vinculado y desde otras tareas del mismo solicitante.

---

## 4. Criterios de Aceptación y Verificación

- [x] Al vincular una tarea con un equipo que tiene fuero real, `solicitanteFuero` se actualiza automáticamente y deja de figurar como `"Sin fuero informado"`.
- [x] En el Dashboard Anual, las tareas con `"Sin fuero informado"` pero vinculadas a un equipo con fuero (o cuyo solicitante ya tiene fuero conocido) se agrupan bajo su fuero real.
- [x] `V37` completa en MySQL el fuero de las tareas ya vinculadas a equipos al reiniciar el servidor.
- [x] Cero llamadas LDAP de red durante la carga del Dashboard Anual (`ADR-010`).
- [x] `sh ./mvnw --batch-mode test` finaliza en `BUILD SUCCESS` (202 tests ejecutados, 0 fallos).
