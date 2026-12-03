# SPEC-006: Unificación Canónica de Técnicos en Rendimiento del Taller

- **Estado:** IMPLEMENTADO *(Paso 4 SDD - Validado)*
- **Fecha:** 2026-12-03
- **Módulo afectado:** `tareas` (`TareaTecnicaService`)
- **ADRs / Docs relacionados:** `ADR-004`, `SPEC-005`
- **Requiere migración Flyway:** No (resolución y unificación en memoria al calcular estadísticas sin alterar registros históricos)

---

## 1. Problema y Objetivo Funcional

- **Problema actual:**
  En el panel **Rendimiento del Taller**, una misma persona puede aparecer duplicada bajo dos tarjetas distintas (por ejemplo: `fmurad` con `112` tareas y `Hector Farid Murad` con `3` tareas) porque algunas tareas históricas guardaron el `username` en `responsable` y otras el nombre completo. Además, cuentas como `gmurad` o `fmurad` se muestran como `username` cuando no tienen cargado `nombreVisible` distinto en la tabla `usuarios`, aunque Active Directory sí conoce su nombre completo.
- **Objetivo:**
  Unificar automáticamente todas las variantes de un mismo técnico (username, nombre completo en BD local, nombre completo en caché de Active Directory y coincidencia de inicial + apellido sin tildes) **antes de sumar y agrupar** en `TareaTecnicaService.obtenerRendimientoTecnicos(...)`, mostrando siempre su **nombre completo real** y la **suma total unificada** (`112 + 3 = 115`).
- **Fuera de alcance (explícito):**
  - No se modifican registros históricos en MySQL ni el esquema de base de datos.
  - No se cambia la firma del constructor de `TareaTecnicaService` ni el formato JSON de `EstadisticasRendimientoTecnico`.

---

## 2. Contratos y Reglas de Unificación

1. **Mapa de identidades canónicas (en `obtenerRendimientoTecnicos`):**
   - Se carga `usuarioSistemaRepository.findAll()` y se consultan los nombres visibles cacheados de `activeDirectoryDomainService.resolverNombresVisiblesCacheados(...)` para todos los valores crudos de `responsable` presentes en las tareas cerradas.
   - Para cada usuario conocido (`username` + `nombreVisible`), se normalizan (minúsculas, sin tildes/espacios extra) tanto el `username` como el `nombreVisible` apuntando al mismo **identificador canónico** (`username` en minúsculas) y al mejor **nombre visible** (priorizando el nombre real completo con espacios sobre el `username` crudo).
2. **Heurística segura para registros históricos con nombre completo sin cruce directo:**
   - Si en el mismo conjunto de tareas existe un `username` corto (ej. `fmurad`) y un nombre completo (ej. `Hector Farid Murad`) donde la primera letra de alguno de los nombres de pila + el apellido coinciden exactamente con el `username` (`f` + `murad` == `fmurad`) de forma unívoca (sin ambigüedad con otro técnico del taller), ambos se unifican bajo la misma identidad canónica mostrando el nombre completo (`Hector Farid Murad`) y sumando sus tareas (`112 + 3 = 115`).
3. **Agrupación y distribución consistente:**
   - Tanto el conteo total por técnico como sus distribuciones internas (`fueros`, `usuarios`, `tipos`) se calculan sobre la lista unificada de tareas de esa persona.

---

## 3. Archivos a Crear / Modificar

- `src/main/java/ar/gov/justiciajujuy/sanpedro/inventario/tareas/TareaTecnicaService.java` — Agregar resolución canónica de técnicos antes de agrupar en `obtenerRendimientoTecnicos(...)`.

---

## 4. Criterios de Aceptación y Verificación

- [ ] `fmurad` (`112`) y `Hector Farid Murad` (`3`) se unifican automáticamente en una sola tarjeta `Hector Farid Murad` con `115` tareas resueltas.
- [ ] Los usuarios que tienen nombre real en Active Directory (como `gmurad`) muestran su nombre real en lugar del `username`.
- [ ] No se fusionan por error dos personas distintas con el mismo apellido si la inicial no coincide (ej. `gmurad` y `fmurad` permanecen separados).
- [ ] Hacer clic en la tarjeta del técnico sigue filtrando sus tareas correctamente.
- [ ] `sh ./mvnw --batch-mode test` finaliza en `BUILD SUCCESS`.
