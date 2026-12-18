# Índice de Especificaciones (SDD - Spec-Driven Development)

Este directorio contiene las especificaciones funcionales y técnicas (`SPEC-XXX`) de **Inventario Modular**.
Toda nueva funcionalidad, mejora visual o refactor relevante debe contar con su Spec aprobada antes de escribir código, siguiendo [TEMPLATE.md](TEMPLATE.md) y la regla del proyecto `.agents/rules/sdd-workflow.md`.

## Ciclo de vida de una Spec

`BORRADOR` → *(aprobación humana)* → `APROBADO` → *(implementación + tests)* → `IMPLEMENTADO`

## Registro de Especificaciones

| ID | Título | Módulo | Estado | Fecha | Archivo |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **SPEC-001** | Modo Modal a Pantalla Completa y Consola de Taller para Equipos (`/admin/equipos`) | `equipos` | `IMPLEMENTADO` | 2026-11-26 | [SPEC-001-equipos-pantalla-completa.md](SPEC-001-equipos-pantalla-completa.md) |
| **SPEC-002** | Modernización Visual Profesional con Líneas Delicadas (Tema Claro por defecto) | `ui-global` | `IMPLEMENTADO` | 2026-12-02 | [SPEC-002-modernizacion-visual-institucional.md](SPEC-002-modernizacion-visual-institucional.md) |
| **SPEC-003** | Simplificación de Ubicaciones Físicas (Código, Edificio, Piso, Estado) | `ubicaciones` | `IMPLEMENTADO` | 2026-12-02 | [SPEC-003-simplificacion-ubicaciones-fisicas.md](SPEC-003-simplificacion-ubicaciones-fisicas.md) |
| **SPEC-004** | Compactación de Cabecera del Visor de Tareas (`/admin/tareas/visor`) | `tareas` | `IMPLEMENTADO` | 2026-12-03 | [SPEC-004-compactacion-visor-tareas.md](SPEC-004-compactacion-visor-tareas.md) |
| **SPEC-005** | Rediseño Claro del Panel de Rendimiento Técnico (`/admin/tareas/visor`) | `tareas` | `IMPLEMENTADO` | 2026-12-03 | [SPEC-005-rendimiento-tecnico-claro.md](SPEC-005-rendimiento-tecnico-claro.md) |
| **SPEC-006** | Unificación Canónica de Técnicos en Rendimiento del Taller | `tareas` | `IMPLEMENTADO` | 2026-12-03 | [SPEC-006-unificacion-tecnicos-rendimiento.md](SPEC-006-unificacion-tecnicos-rendimiento.md) |
| **SPEC-007** | Nuevo Estilo "Centro de Comando" (Bandeja + Inspector) para Visor de Tareas | `tareas` | `IMPLEMENTADO` | 2026-12-03 | [SPEC-007-visor-centro-comando.md](SPEC-007-visor-centro-comando.md) |
| **SPEC-008** | Visor Compacto (Pendientes de Hoy + Consulta y Estadísticas por Usuario/Técnico) | `tareas` | `IMPLEMENTADO` | 2026-12-03 | [SPEC-008-visor-compacto-pendientes-estadisticas.md](SPEC-008-visor-compacto-pendientes-estadisticas.md) |
| **SPEC-009** | Sistema Visual Institucional Global de Alto Contraste (`/admin/*`) | `ui-global` | `IMPLEMENTADO` | 2026-12-03 | [SPEC-009-sistema-visual-institucional-global.md](SPEC-009-sistema-visual-institucional-global.md) |
| **SPEC-010** | Alineación Visual Institucional de Equipos y Plano Físico (`/admin/equipos`) | `equipos` | `IMPLEMENTADO` | 2026-12-03 | [SPEC-010-alineacion-visual-equipos-plano.md](SPEC-010-alineacion-visual-equipos-plano.md) |
| **SPEC-011** | Alineación Visual Institucional de Acceso y Web Móvil LAN (`/login`, `/403`, `/movil/*`) | `ui-global / movil` | `IMPLEMENTADO` | 2026-12-03 | [SPEC-011-alineacion-visual-acceso-y-movil.md](SPEC-011-alineacion-visual-acceso-y-movil.md) |
| **SPEC-012** | Corrección de Timeout (`signal timed out`) en App Móvil en Producción por LDAP N+1 | `movil / ad` | `IMPLEMENTADO` | 2026-12-04 | [SPEC-012-fix-timeout-ldap-movil-produccion.md](SPEC-012-fix-timeout-ldap-movil-produccion.md) |
| **SPEC-013** | Base de Conocimiento y Buscador de Soluciones del Taller (`/admin/soluciones`) | `tareas / soluciones` | `IMPLEMENTADO` | 2026-12-11 | [SPEC-013-base-conocimiento-soluciones.md](SPEC-013-base-conocimiento-soluciones.md) |
| **SPEC-014** | Dashboard Interactivo Anual de Trabajo (por Técnico, Fuero y Usuario) y Unificación de `fmurad` | `reportes / tareas` | `IMPLEMENTADO` | 2026-12-17 | [SPEC-014-dashboard-anual-trabajo.md](SPEC-014-dashboard-anual-trabajo.md) |
| **SPEC-015** | Migración de Tareas de `fmurad` a `hfmurad` y Unificación Canónica en `hfmurad` | `tareas / reportes / db` | `IMPLEMENTADO` | 2026-12-18 | [SPEC-015-migracion-usuario-fmurad-a-hfmurad.md](SPEC-015-migracion-usuario-fmurad-a-hfmurad.md) |
| **SPEC-016** | Resolución Automática de Fuero en Tareas Vinculadas y Dashboard Anual | `tareas / reportes / db` | `IMPLEMENTADO` | 2026-12-18 | [SPEC-016-resolucion-automatica-fuero-tareas.md](SPEC-016-resolucion-automatica-fuero-tareas.md) |
