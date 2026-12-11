# SPEC-013: Base de Conocimiento y Buscador de Soluciones del Taller (`/admin/soluciones`)

- **Estado:** IMPLEMENTADO *(Aprobado por el usuario y verificado con tests `*Solucion*,*Tarea*`: 47/47 OK)*
- **Fecha:** 2026-12-11
- **Módulo afectado:** `tareas` / `soluciones` (`/admin/soluciones`, `/api/v1/soluciones`)
- **ADRs relacionados:** `ADR-002`, `ADR-006`, `ADR-009`, `ADR-010`
- **Requiere migración Flyway:** Sí (`V35__base_conocimiento_soluciones.sql` — sin modificar `V1..V34`)

---

## 1. Problema y Objetivo Funcional

- **Problema actual:**
  Los técnicos del taller resuelven frecuentemente incidentes repetitivos (impresoras, tokens de firma digital, SIGJ, red, hardware), pero las soluciones quedan dispersas en notas de cierre y comentarios de tareas cerradas antiguas. Sugerir automáticamente soluciones mientras se escribe el *"Título del requerimiento"* al crear una tarea resulta incómodo e interrumpe la carga rápida.
- **Objetivo:**
  Crear un espacio dedicado —**📚 Base de Soluciones (`/admin/soluciones`)**— con un buscador rápido que permita:
  1. **Guardar y organizar problemas frecuentes con su solución paso a paso** (manualmente o promoviendo con 1 clic cualquier tarea ya resuelta).
  2. **Buscar problemas similares al instante** tanto en las **Soluciones Guardadas** como en el **Historial de Tareas Cerradas** (aprovechando desde el primer día los ~900 casos históricos ya resueltos en la base).
  3. **Acceder sin interrumpir la carga de tareas:** sin popups automáticos al escribir el título, solo un acceso directo discreto (`📚 Soluciones`) en el visor y menú general.
- **Fuera de alcance (explícito):**
  - No se agregan sugerencias automáticas ni popups mientras el usuario tipea el *"Título del requerimiento"* en Nueva Tarea.
  - No se realizan consultas LDAP/AD al buscar soluciones (`ADR-010`).
  - No se modifica el flujo de estados ni el modelo de `TareaTecnica`.

---

## 2. Contratos, Reglas de Negocio y UX

### Reglas funcionales / de negocio
1. **Dos fuentes en una sola pantalla (`/admin/soluciones`):**
   - **Soluciones Guardadas (Base curada):** artículos técnicos con `titulo`, `categoria`, `sintoma`, `solucion`, `etiquetas`, `tareaOrigenId` (opcional), `creadoPor`, `actualizadoPor`, `vecesUtil`, `creadoEn`, `actualizadoEn`.
   - **Historial de Tareas Resueltas:** búsqueda full-text (`LIKE` normalizado multi-palabra sobre `titulo`, `descripcion`, `observaciones_cierre` y comentarios) únicamente sobre tareas con `estado = 'CERRADA'`, mostrando cómo se resolvió (nota de cierre + comentarios del técnico) y un botón **`⭐ Guardar en Base`** que precarga el formulario de nueva solución con los datos de esa tarea.
2. **Categorías predefinidas:**
   - `IMPRESORAS` (Impresoras y Escáneres)
   - `FIRMA_SIGJ` (SIGJ / Firma Digital / Tokens)
   - `RED_INTERNET` (Red, IPs y Conectividad)
   - `HARDWARE_PC` (Hardware / PC / Monitores)
   - `SOFTWARE_SO` (Windows, Office y Software)
   - `USUARIOS_AD` (Active Directory / Accesos)
   - `TELEFONIA` (Telefonía / Central)
   - `OTROS` (Otros)
3. **Búsqueda por similitud práctica (multi-palabra sin dependencias externas):**
   - Al escribir una consulta (ej. `"impresora hp atascada"` o `"token safenet"`), se divide en palabras clave significativas (ignorando conectores cortos de ≤ 2 letras) y se rankean primero las coincidencias con mayor cantidad de palabras encontradas en `titulo`, `etiquetas`, `sintoma` y `solucion`.
4. **Feedback de utilidad:**
   - Botón `👍 Me sirvió (+1)` en cada solución guardada para destacar las soluciones más usadas por el taller.

### Diseño Visual / UX
- **Estética institucional (`SPEC-002` / `SPEC-008` / `SPEC-009`):** paleta Poder Judicial (`#006f99`, `#005777`, `#014760`, `#dceef7`, `#ffffff`), tipografía compacta (`12px`–`13px`), tema claro por defecto y soporte completo para `data-theme="dark"`.
- **Layout limpio:**
  - Barra superior con buscador grande principal (`🔎 Buscar por síntoma, error, equipo o palabra clave…`), selector de categoría y botón **`➕ Nueva Solución`**.
  - Dos pestañas claras con contadores en vivo: **`📚 Soluciones Guardadas`** y **`🔎 Historial de Tareas Resueltas`**.
  - Tarjetas/filas compactas expandibles con el problema arriba, la solución destacada en bloque verde suave (`✔ Solución`) y botones `📋 Copiar solución`, `👍 Útil`, `✏️ Editar` (y `⭐ Guardar en Base` en el historial).
- **Acceso desde `/admin/tareas/visor`:** botón discreto `📚 Soluciones` en el menú `⚙️ Herramientas ▾` (o enlace en la cabecera principal) para no recargar la barra superior.

### API / Controladores
- `GET /admin/soluciones` — Vista MVC de la Base de Soluciones (soporta `?q=...&categoria=...`).
- `GET /api/v1/soluciones?q=&categoria=` — Busca en soluciones guardadas (JSON).
- `GET /api/v1/soluciones/historial?q=` — Busca en tareas `CERRADA` similares (máx. 30 resultados, con nota de cierre y comentarios, sin llamadas LDAP).
- `POST /api/v1/soluciones` — Crea una nueva solución (manual o promovida desde `tareaOrigenId`).
- `PUT /api/v1/soluciones/{id}` — Edita una solución existente.
- `POST /api/v1/soluciones/{id}/util` — Incrementa `veces_util` en +1.
- `DELETE /api/v1/soluciones/{id}` — Elimina una solución (solo administradores/editores de tareas).

### Seguridad y Roles
- **Lectura / Búsqueda (`/admin/soluciones`, `GET /api/v1/soluciones*`):** usuarios autenticados con permiso `TAREAS:VER`.
- **Crear / Editar / Marcar útil:** usuarios con permiso `TAREAS:EDITAR` o `TAREAS:CREAR`.
- **Eliminar:** solo usuarios con permiso `TAREAS:EDITAR` o rol administrador.

### Base de Datos / Flyway
- Nueva migración **`src/main/resources/db/migration/V35__base_conocimiento_soluciones.sql`**:
  ```sql
  CREATE TABLE base_conocimiento_soluciones (
      id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
      titulo VARCHAR(180) NOT NULL,
      categoria VARCHAR(40) NOT NULL,
      sintoma VARCHAR(1000) NOT NULL,
      solucion VARCHAR(3000) NOT NULL,
      etiquetas VARCHAR(300),
      tarea_origen_id BIGINT,
      creado_por VARCHAR(120) NOT NULL,
      actualizado_por VARCHAR(120),
      veces_util INT NOT NULL DEFAULT 0,
      creado_en TIMESTAMP NOT NULL,
      actualizado_en TIMESTAMP NOT NULL
  );
  CREATE INDEX idx_soluciones_categoria ON base_conocimiento_soluciones (categoria);
  CREATE INDEX idx_soluciones_tarea_origen ON base_conocimiento_soluciones (tarea_origen_id);
  ```
  *(Compatible con H2 en tests y PostgreSQL/MySQL en producción).*

---

## 3. Archivos a Crear / Modificar

- `src/main/resources/db/migration/V35__base_conocimiento_soluciones.sql` — Nueva tabla e índices.
- `src/main/java/.../tareas/CategoriaSolucion.java` — Enum de categorías técnicas.
- `src/main/java/.../tareas/SolucionConocimiento.java` — Entidad JPA.
- `src/main/java/.../tareas/SolucionConocimientoRepository.java` — Repositorio Spring Data JPA.
- `src/main/java/.../tareas/SolucionConocimientoService.java` — Lógica de búsqueda multi-palabra rankeada, CRUD, contador útil y búsqueda en historial de tareas cerradas.
- `src/main/java/.../web/SolucionConocimientoController.java` — Endpoints MVC (`/admin/soluciones`) y REST (`/api/v1/soluciones/**`).
- `src/main/resources/templates/admin/soluciones.html` — Vista institucional compacta con buscador unificado y modal de alta/edición.
- `src/main/resources/templates/admin/tareas-visor.html` y `src/main/resources/templates/fragments/nav.html` — Enlace discreto `📚 Soluciones`.
- `src/test/java/.../tareas/SolucionConocimientoServiceTests.java` y `SolucionConocimientoControllerTests.java` — Tests unitarios e integración.

---

## 4. Criterios de Aceptación y Verificación

- [x] Se puede crear, editar, buscar y eliminar una solución en `/admin/soluciones`.
- [x] Al buscar palabras clave (ej. `"token firma"` o `"impresora"`), devuelve soluciones guardadas ordenadas por relevancia y también coincidencias del historial de tareas `CERRADA` con sus notas de cierre y comentarios.
- [x] Desde cualquier resultado del historial se puede hacer clic en `⭐ Guardar en Base` para promover esa resolución a una guía permanente.
- [x] Escribir el *"Título del requerimiento"* al crear una tarea nueva sigue limpio, sin popups ni interrupciones.
- [x] Cero llamadas LDAP durante las búsquedas (`ADR-010`).
- [x] Funciona correctamente en tema claro y tema nocturno (`data-theme="dark"`).
- [x] `.\mvnw.cmd --batch-mode -o "-Dtest=*Solucion*,*Tarea*" test` finaliza en `BUILD SUCCESS`.
