# SPEC-010: Alineación Visual Institucional de Equipos y Plano Físico (`/admin/equipos`)

- **Estado:** IMPLEMENTADO *(Paso 4 SDD - Validado)*
- **Fecha:** 2026-12-03
- **Módulo afectado:** `equipos` (`/admin/equipos`)
- **ADRs relacionados:** `ADR-008`, `ADR-009`, `SPEC-001`, `SPEC-009`
- **Requiere migración Flyway:** No (cambio 100 % en capa CSS)

---

## 1. Problema y Objetivo Funcional

- **Problema actual:** `plano-equipos.css` mantiene acentos dispersos (`#0284c7`, `#0b4258`, `#2c6a82`) heredados de iteraciones anteriores, por lo que al pasar de `/admin` o `/admin/tareas/visor` a `/admin/equipos` se nota un salto cromático en el modo pantalla completa, mosaico de fueros, barras de vista, menús desplegables y tarjetas de oficinas/equipos.
- **Objetivo:** Alinear completamente `plano-equipos.css` con la paleta institucional unificada de `SPEC-009` (`#0f172a` navy, `#014760` cian institucional, `#38bdf8` acento celeste y `#10b981` verde esmeralda para estados sincronizados), preservando intacto todo el comportamiento de `SPEC-001` y las coordenadas SVG de `plano-equipos.js`.
- **Fuera de alcance (explícito):**
  - No se modifica `plano-equipos.js`, `EquipoPageController.java` ni bindings Thymeleaf de `equipos.html`.
  - No se alteran dimensiones estructurales que afecten el cálculo de líneas SVG de impresoras de red.

---

## 2. Contratos, Reglas de Negocio y UX

- **Alineación cromática (Claro y Oscuro `data-theme="dark"`):**
  - Barra superior unificada (`.equipos-unified-bar`, `.plano-toolbar`), menú desplegable (`.equipos-dd-menu`) y selector de vistas (`.view-switcher-bar`, `.view-switch-btn.is-active`) usando `#0f172a`, `#014760`, `#38bdf8` y superficies `#ffffff` / `#0f172a`.
  - **Mosaico de Fueros (`.fuero-mosaico-card`):** borde superior institucional `#014760` (ámbar `#d97706` cuando `.has-pending`), contadores con `tabular-nums`, chips de dependencias limpios y foco visible `#38bdf8`.
  - **Salas y Puestos en Croquis (`.plano-room`):** borde fino, cabeceras de alto contraste y semáforos técnicos en `#10b981` (sincronizado), `#d97706` (pendiente) y `#38bdf8` (impresora/red).
  - **Botones y pestañas de piso (`.plano-floor-tab`, `.equipos-dd-btn`):** estado activo en `#0f172a` (claro) / `#014760` con borde `#38bdf8` (oscuro).

---

## 3. Archivos a Crear / Modificar

- `src/main/resources/static/css/plano-equipos.css` — Capa de alineación visual `SPEC-010`.
- `docs/specs/SPEC-010-alineacion-visual-equipos-plano.md` — Esta especificación.
- `docs/specs/README.md` — Registro de `SPEC-010`.

---

## 4. Criterios de Aceptación y Verificación

- [x] `/admin/equipos` (Mosaico de Fueros, Explorador, Matriz Técnica y Croquis) usa la misma paleta `#0f172a` / `#014760` / `#38bdf8` / `#10b981` en claro y oscuro.
- [x] El modo pantalla completa (`SPEC-001`), sub-modales `<dialog>` y líneas SVG de `plano-equipos.js` continúan funcionando sin desajustes.
- [x] `.\mvnw.cmd --batch-mode test` finaliza en `BUILD SUCCESS`.
