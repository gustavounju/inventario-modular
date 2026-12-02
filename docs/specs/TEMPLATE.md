# SPEC-XXX: <Título corto y descriptivo>

- **Estado:** BORRADOR *(BORRADOR → APROBADO → IMPLEMENTADO)*
- **Fecha:** AAAA-MM-DD
- **Módulo afectado:** `<equipos | stock | tareas | actas | usuarios | reportes | red | telefonia | ui-global>`
- **ADRs relacionados:** `ADR-002`, `...` *(revisar `docs/decisions/`)*
- **Requiere migración Flyway:** No / Sí (`V[SIGUIENTE]__descripcion.sql` — nunca modificar `V1..V34` existentes)

---

## 1. Problema y Objetivo Funcional

- **Problema actual:** Describir brevemente qué falla, estorba o falta en la operatoria real del taller o juzgados.
- **Objetivo:** Qué resultado concreto se busca lograr.
- **Fuera de alcance (explícito):** Qué NO se va a tocar en esta Spec para evitar desvíos.

---

## 2. Contratos, Reglas de Negocio y UX

- **Reglas funcionales / de negocio:** Comportamiento esperado, validaciones y casos borde.
- **Diseño Visual / UX (si aplica):** Layout, tema claro/nocturno (`data-theme`), responsividad y accesibilidad.
- **API / Controladores (si aplica):** Rutas (`GET/POST /admin/...` o `/api/v1/...`), parámetros y respuestas.
- **Seguridad y Roles:** Permisos requeridos (`ADMIN`, `TECNICO`, `TELEFONISTA`, `AUDITOR`, etc.).
- **Base de Datos / Flyway (si aplica):** Nueva tabla/columna/índice en migración nueva.

---

## 3. Archivos a Crear / Modificar

- `ruta/al/archivo1` — descripción breve del cambio.
- `ruta/al/archivo2` — descripción breve del cambio.

---

## 4. Criterios de Aceptación y Verificación

- [ ] Criterio funcional / visual 1.
- [ ] Criterio funcional / visual 2.
- [ ] Funciona correctamente en tema claro y tema nocturno (`data-theme="dark"`).
- [ ] No rompe permisos ni flujos existentes.
- [ ] `sh ./mvnw --batch-mode test` finaliza en `BUILD SUCCESS`.
