# SPEC-003: Simplificación del Módulo de Ubicaciones Físicas (`/admin/ubicaciones`)

- **Estado:** BORRADOR *(Pendiente de aprobación humana — Paso 2 SDD)*
- **Fecha:** 2026-12-02
- **Módulo afectado:** `ubicaciones` (`/admin/ubicaciones`)
- **ADRs relacionados:** `ADR-002`, `ADR-006`
- **Requiere migración Flyway:** No (se reutilizan las columnas existentes en BD sin modificar migraciones `V1..V34` ni romper otros módulos)

---

## 1. Problema y Objetivo Funcional

- **Problema actual:**
  La pantalla de **Ubicaciones Físicas** (`/admin/ubicaciones`) solicita y muestra 10 campos (`Código`, `Nombre`, `Tipo`, `Estado`, `Fuero`, `Responsable`, `Edificio`, `Piso`, `Observaciones` y checkbox `Activo`), además de un banner introductorio extenso de 3 pasos. En la operación diaria solo se necesita registrar la estructura edilicia básica.
- **Objetivo:**
  Simplificar completamente el catálogo, los filtros, el formulario de alta y el formulario de edición de `/admin/ubicaciones` para gestionar **únicamente 4 datos**:
  1. **Código** (`codigo`)
  2. **Edificio (Nombre)** (`nombre` / `edificio`)
  3. **Piso** (`piso`)
  4. **Estado** (`estado`: `ACTIVA`, `INACTIVA`, etc.)
- **Fuera de alcance (explícito):**
  - No se eliminan columnas de la base de datos ni se crean migraciones destructivas (para mantener 100 % de compatibilidad con `Equipos`, `Muebles`, `Actas` y la API REST existente).
  - No se modifican permisos de seguridad (`UBICACIONES:VER` / `UBICACIONES:EDITAR`).

---

## 2. Contratos, Reglas de Negocio y UX

- **Mapeo de los 4 campos sin romper compatibilidad interna:**
  - `codigo`: obligatorio, único (sin distinción de mayúsculas).
  - `nombre` (**Edificio (Nombre)**): obligatorio. Al guardar desde el formulario web, si `edificio` no se envía por separado, se guarda automáticamente el mismo valor de `nombre` en `edificio` para que el Plano por Piso de Equipos y los listados que lean `edificio` o `nombre` sigan funcionando correctamente.
  - `piso`: texto libre opcional/recomendado (ej. `Planta Baja`, `1° Piso`, `2° Piso`).
  - `estado`: obligatorio (`EstadoUbicacion`: `ACTIVA`, etc.). El booleano interno `activo` se calcula automáticamente como `estado == EstadoUbicacion.ACTIVA` (se elimina el checkbox duplicado).
  - `tipo`: se asigna automáticamente `TipoUbicacion.OFICINA` por defecto cuando no viene informado.
- **Interfaz `/admin/ubicaciones`:**
  - **Tabla principal:** 5 columnas limpias: `Código` | `Edificio (Nombre)` | `Piso` | `Estado` | `Acción`.
  - **Filtros:** Solo `Buscar` (código, edificio o piso) y `Estado` (se oculta el filtro de `Tipo`).
  - **Alta y Edición:** Grilla limpia de solo 4 campos (`Código`, `Edificio (Nombre)`, `Piso`, `Estado`).
  - Se elimina el banner guía extenso de 3 pasos para mantener una pantalla limpia y profesional alineada con `SPEC-002`.

---

## 3. Archivos a Crear / Modificar

- `src/main/java/ar/gov/justiciajujuy/sanpedro/inventario/web/UbicacionPageController.java` — Ajustar `UbicacionForm.toCommand()` para sincronizar `edificio = nombre`, derivar `activo = (estado == EstadoUbicacion.ACTIVA)` y mantener `TipoUbicacion.OFICINA` por defecto.
- `src/main/resources/templates/admin/ubicaciones.html` — Simplificar tabla, filtros, formulario de alta y formulario de edición a únicamente los 4 campos (`Código`, `Edificio (Nombre)`, `Piso`, `Estado`).

---

## 4. Criterios de Aceptación y Verificación

- [ ] El formulario de alta de `/admin/ubicaciones` muestra únicamente: **Código**, **Edificio (Nombre)**, **Piso** y **Estado**.
- [ ] El formulario de edición muestra únicamente esos 4 campos.
- [ ] La tabla de ubicaciones registradas muestra únicamente: **Código**, **Edificio (Nombre)**, **Piso**, **Estado** y **Acción**.
- [ ] Al crear o editar una ubicación, el campo `edificio` queda sincronizado con el nombre ingresado y `activo` coincide con `Estado == ACTIVA`.
- [ ] Los selectores de ubicación en `/admin/equipos` y demás módulos siguen funcionando sin errores.
- [ ] `sh ./mvnw --batch-mode test` finaliza en `BUILD SUCCESS`.
