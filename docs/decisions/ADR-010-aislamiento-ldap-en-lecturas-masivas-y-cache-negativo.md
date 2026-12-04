# ADR-010: Aislamiento de consultas LDAP en listados masivos y caché negativo de Active Directory

## Estado

Aceptada (2026-12-04).

## Contexto

En **Modo Producción**, Inventario Modular integra Active Directory (LDAP de solo lectura, según `ADR-004`) para validar solicitantes y resolver el fuero/oficina de cada usuario.

Al crecer el historial de tareas técnicas (~900+ registros), la serialización de listados completos (`GET /api/v1/tareas-tecnicas`, usado por la app móvil `/movil/tareas` al iniciar, crear o finalizar tareas) ejecutaba `TareaTecnicaService.toDetalle(...)` sobre cada fila. Para toda tarea sin fuero persistido en base de datos, `toDetalle` invocaba una consulta sincrónica a LDAP (`obtenerFueroDeUsuario`). Además, los resultados vacíos o `"Sin fuero informado"` no se cacheaban, generando una **tormenta N+1 de consultas LDAP** que excedía los 15 segundos y provocaba `signal timed out` y `No conectado` en la aplicación móvil.

## Decisión

Se establece como regla arquitectónica permanente para toda integración con Active Directory en Inventario Modular:

1. **Cero llamadas LDAP de red dentro de listados o serializaciones masivas (`toDetalle`, reportes, tablas):**
   - Los mapeos de listados deben leer exclusivamente datos persistidos en base de datos o el caché en memoria sin I/O (`ActiveDirectoryDomainService.obtenerFueroDeUsuarioEnCache`).
2. **Consultas LDAP sincrónicas solo en operaciones puntuales:**
   - La resolución contra AD se limita a operaciones unitarias (alta/edición de una tarea en `resolverSolicitante`, login, autocompletado con debounce o sincronización explícita bajo demanda).
3. **Caché negativo obligatorio en `ActiveDirectoryDomainService`:**
   - Cuando una consulta LDAP por usuario no encuentra resultado o devuelve `"Sin fuero informado"`, el resultado negativo se almacena en `fueroUsuarioCache` mediante un centinela (`""`) para evitar re-consultar repetidamente el controlador de dominio.
   - `existeUsuario(username)` reutiliza `nombreVisibleCache` cuando el usuario ya fue resuelto previamente por el autocompletado.
4. **Resiliencia en clientes móviles (`movil-tareas.js`):**
   - Las peticiones HTTP móviles utilizan un timeout de 30 segundos y traducen `TimeoutError` a un mensaje comprensible en español.

## Consecuencias

### Positivas
- El tiempo de respuesta de `GET /api/v1/tareas-tecnicas` y `/admin/tareas/visor` en Producción baja de >15 segundos a pocos milisegundos, eliminando `signal timed out` y `No conectado`.
- Se protege al controlador de dominio del Poder Judicial contra ráfagas N+1 de consultas LDAP.
- La app móvil puede crear, tomar y finalizar tareas de forma fluida en Producción.

### Trade-offs / A tener en cuenta
- Las tareas históricas sin fuero en BD mostrarán el fuero resuelto desde AD únicamente cuando ese usuario ya esté en caché en memoria o tras ejecutar la acción explícita **"Sincronizar Active Directory"** desde el visor.

## Referencias

- `docs/decisions/ADR-004-login-active-directory-solo-lectura.md`
- `docs/specs/SPEC-012-fix-timeout-ldap-movil-produccion.md`
