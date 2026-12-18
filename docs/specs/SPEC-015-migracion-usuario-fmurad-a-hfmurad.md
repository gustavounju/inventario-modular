# SPEC-015: Migración de Tareas de `fmurad` a `hfmurad` y Unificación Canónica en `hfmurad`

- **Estado:** IMPLEMENTADO *(BORRADOR → APROBADO → IMPLEMENTADO)*
- **Fecha:** 2026-12-18
- **Módulo afectado:** `tareas` / `reportes` / `db`
- **ADRs relacionados:** `ADR-004`, `ADR-007`, `ADR-010`, `SPEC-006`, `SPEC-014`
- **Requiere migración Flyway:** Sí — nueva migración aditiva e idempotente `V36__unificar_usuario_fmurad_a_hfmurad.sql` (sin modificar `V1..V35` existentes), registrada en `spring.sql.init.schema-locations` de los perfiles `local`, `prod`, `casa` y `trabajo`.

---

## 1. Problema y Objetivo Funcional

- **Problema actual:**
  - El usuario real de Active Directory y del sistema es **`hfmurad`** (**Hector Farid Murad**). La cuenta `fmurad` no existe.
  - Todas las tareas históricas fueron cargadas con el usuario incorrecto `fmurad` (y en algunos casos con el texto `"Hector Farid Murad"` / `"Héctor Farid Murad"`), por lo que al iniciar sesión con `hfmurad` (web y app móvil) esas tareas no figuran asignadas a su usuario real, y en el Dashboard Anual (`SPEC-014`) la clave canónica figuraba como `@fmurad`.
- **Objetivo:**
  1. **Migrar en base de datos** (de forma segura e idempotente vía `V36__unificar_usuario_fmurad_a_hfmurad.sql`) todas las tareas, comentarios, avisos y soluciones asociadas a `fmurad` (y variantes de nombre completo en `responsable`/`creado_por`/`autor`) al usuario real **`hfmurad`**.
  2. **Actualizar `IdentidadTecnicoResolver`** para que la clave canónica oficial sea **`hfmurad`** (unificando `hfmurad`, `fmurad`, `Hector Farid Murad`, `Héctor Farid Murad` y `Farid Murad` siempre bajo clave `@hfmurad` y nombre visible **`Hector Farid Murad`**).
- **Fuera de alcance (explícito):**
  - No se elimina ni modifica manualmente ningún registro de `usuarios` que pueda generar conflictos de clave única; solo se asegura que si `hfmurad` existe en `usuarios` con nombre visible vacío o igual al username, se complete con `Hector Farid Murad`.
  - No se modifican ni renombran migraciones `V1..V35` existentes.

---

## 2. Contratos, Reglas de Negocio y Base de Datos

### 2.1. Migración SQL idempotente (`V36__unificar_usuario_fmurad_a_hfmurad.sql`)
Todas las sentencias `UPDATE` son idempotentes (si se re-ejecutan al reiniciar el servicio no producen duplicados ni errores):
1. `tareas_tecnicas.responsable`: migra `fmurad`, `hector farid murad`, `héctor farid murad`, `farid murad` (case-insensitive / trim) → `'hfmurad'`.
2. `tareas_tecnicas.creado_por`: migra las mismas variantes → `'hfmurad'`.
3. `tareas_tecnicas.solicitante_username`: migra `fmurad` → `'hfmurad'` y completa `solicitante_nombre = 'Hector Farid Murad'` si estaba vacío o como `'fmurad'`.
4. `tareas_tecnicas_comentarios.autor`: migra `fmurad` y variantes de nombre completo → `'hfmurad'`.
5. `tareas_avisos.autor` y `tareas_avisos.destinatario_username`: migra `fmurad` → `'hfmurad'`.
6. `base_conocimiento_soluciones.creado_por`: migra `fmurad` → `'hfmurad'`.
7. `usuarios.nombre_visible`: si existe el usuario `'hfmurad'` con `nombre_visible` vacío o igual a `'hfmurad'`/`'fmurad'`, lo actualiza a `'Hector Farid Murad'`.

### 2.2. Resolución canónica en aplicación (`IdentidadTecnicoResolver`)
- `ALIAS_EXPLICITOS`: `"hfmurad"`, `"fmurad"`, `"hector farid murad"`, `"farid murad"` → clave canónica **`"hfmurad"`**.
- `NOMBRES_EXPLICITOS`: `"hfmurad"` → **`"Hector Farid Murad"`**.
- Tanto el **Dashboard Anual** (`/admin/reportes/anual`), la **exportación CSV** (`/api/v1/reportes/anual.csv`) como el **Rendimiento del Taller** (`/admin/tareas/visor`) mostrarán `@hfmurad` / **`Hector Farid Murad`** de forma unificada.

---

## 3. Archivos a Crear / Modificar

- `src/main/resources/db/migration/V36__unificar_usuario_fmurad_a_hfmurad.sql` *(nuevo)* — Migración SQL idempotente de tareas y tablas relacionadas de `fmurad` → `hfmurad`.
- `src/main/resources/application-local.properties` — Registrar `V36__unificar_usuario_fmurad_a_hfmurad.sql` en `spring.sql.init.schema-locations`.
- `src/main/resources/application-prod.properties` — Registrar `V36__unificar_usuario_fmurad_a_hfmurad.sql` en `spring.sql.init.schema-locations`.
- `src/main/resources/application-casa.properties` — Registrar `V36__unificar_usuario_fmurad_a_hfmurad.sql` en `spring.sql.init.schema-locations`.
- `src/main/resources/application-trabajo.properties` — Registrar `V36__unificar_usuario_fmurad_a_hfmurad.sql` en `spring.sql.init.schema-locations`.
- `src/main/java/ar/gov/justiciajujuy/sanpedro/inventario/tareas/IdentidadTecnicoResolver.java` — Cambiar clave canónica oficial de `fmurad` a `hfmurad` manteniendo todos los alias.
- `src/test/java/ar/gov/justiciajujuy/sanpedro/inventario/reportes/DashboardAnualServiceTest.java` — Validar unificación de `hfmurad`, `fmurad` y `Hector Farid Murad` bajo clave `hfmurad`.

---

## 4. Criterios de Aceptación y Verificación

- [x] Al reiniciar la aplicación en producción/local, `V36__unificar_usuario_fmurad_a_hfmurad.sql` reasigna automáticamente todas las tareas, comentarios, avisos y soluciones de `fmurad` a `hfmurad` sin errores y de forma idempotente.
- [x] En el Dashboard Anual, CSV y Visor de Tareas, `hfmurad`, `fmurad` y `Hector Farid Murad` se unifican bajo la clave canónica **`hfmurad`** (`@hfmurad`) y nombre visible **`Hector Farid Murad`**.
- [x] Al iniciar sesión con `hfmurad` (web o app móvil), todas las tareas migradas figuran correctamente asignadas a su usuario.
- [x] No se modifica ninguna migración `V1..V35` existente.
- [x] `sh ./mvnw --batch-mode test` finaliza en `BUILD SUCCESS` (201 tests ejecutados, 0 fallos).
