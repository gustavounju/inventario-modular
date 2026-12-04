# SPEC-012: Corrección de Timeout (`signal timed out`) en App Móvil en Modo Producción por Tormenta LDAP N+1

- **Estado:** IMPLEMENTADO *(Verificado con tests `*ActiveDirectory*,*Tarea*`)*
- **Fecha:** 2026-12-04
- **Módulos afectados:** `security` (`ActiveDirectoryDomainService`), `tareas` (`TareaTecnicaService`), `movil` (`movil-tareas.js`)
- **ADRs / Docs relacionados:** `ADR-004`, `ADR-010`, `CONTEXT.md`, `SPEC-006`, `SPEC-008`
- **Requiere migración Flyway:** No

---

## 1. Problema y Causa Raíz

- **Síntoma en Producción:**
  Al cambiar el servidor a **Modo Producción** (Active Directory/LDAP habilitado), la aplicación móvil (`/movil/tareas`) mostraba **`No conectado`** y el error **`signal timed out`** cada vez que un técnico iniciaba la app, creaba una tarea o finalizaba una tarea.
- **Causa raíz identificada:**
  1. Al iniciar, crear o finalizar una tarea, `movil-tareas.js` ejecuta `refresh()` → `GET /api/v1/tareas-tecnicas` con `AbortSignal.timeout(15000)`.
  2. `TareaTecnicaService.toDetalle(TareaTecnica)` se invoca sobre todo el listado (~891 tareas) y, para cada tarea sin fuero persistido en BD, invocaba `activeDirectoryDomainService.obtenerFueroDeUsuario(solicitanteUsername)` disparando consultas LDAP sincrónicas por red.
  3. `ActiveDirectoryDomainService.obtenerFueroDeUsuario(...)` no cacheaba resultados vacíos (`results.isEmpty()` o `"Sin fuero informado"`), generando decenas/cientos de consultas LDAP N+1 en cada refresco y superando el límite de 15 segundos.

---

## 2. Diseño de la Solución

1. **Lectura exclusiva de caché en listados (`ActiveDirectoryDomainService.obtenerFueroDeUsuarioEnCache`):**
   - `TareaTecnicaService.toDetalle(...)` consulta únicamente el caché en memoria (`obtenerFueroDeUsuarioEnCache`), eliminando por completo las llamadas LDAP de red al listar tareas.
   - `TareaTecnicaService.resolverSolicitante(...)` (invocado una sola vez al crear/actualizar una tarea) mantiene la consulta a AD para resolver y persistir el fuero en base de datos.
2. **Caché negativo y reuso de caché en `ActiveDirectoryDomainService`:**
   - Se cachea un centinela vacío (`SIN_FUERO_SENTINEL = ""`) en `fueroUsuarioCache` cuando AD devuelve vacío o `"Sin fuero informado"`, evitando re-consultar repetidamente el mismo usuario.
   - `existeUsuario(username)` verifica `nombreVisibleCache` antes de abrir una nueva consulta LDAP cuando el usuario ya fue cargado por el autocompletado.
3. **Resiliencia en `movil-tareas.js`:**
   - Se amplía `AbortSignal.timeout` de `15000 ms` a `30000 ms` y se traduce `TimeoutError` a un mensaje claro en español.

---

## 3. Criterios de Aceptación y Verificación

- [x] `obtenerFueroDeUsuarioEnCache(username)` nunca ejecuta consultas LDAP y devuelve el valor cacheado o `null`.
- [x] `obtenerFueroDeUsuario(username)` cachea resultados vacíos para no repetir consultas LDAP fallidas/vacías.
- [x] `GET /api/v1/tareas-tecnicas`, `POST /api/v1/tareas-tecnicas` y `PATCH /api/v1/tareas-tecnicas/{id}/estado` responden sin disparar tormentas LDAP N+1.
- [x] Suite Maven `.\mvnw.cmd --batch-mode -o "-Dtest=*ActiveDirectory*,*Tarea*" test` verde con 0 fallos.
