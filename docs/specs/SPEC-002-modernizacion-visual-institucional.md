# SPEC-002: Modernización Visual Profesional con Líneas Delicadas (Paleta Institucional)

- **Estado:** IMPLEMENTADO *(Aprobado e implementado con Tema Nocturno por defecto — Paso 4 SDD)*
- **Fecha:** 2026-12-02
- **Módulo afectado:** `ui-global` (todas las pantallas administrativas que cargan `admin.css`)
- **ADRs / Docs relacionados:** `docs/arquitectura_visual.md`, `SPEC-001`
- **Requiere migración Flyway:** No (cambio 100 % en capa visual CSS)

---

## 1. Problema y Objetivo Funcional

- **Problema actual:**
  Las reglas heredadas al final de `admin.css` fuerzan un aspecto cuadrado y rígido (`border-radius: 0 !important`, recuadros con borde grueso en cada enlace del menú lateral, sombras pesadas, cabecera alta de `117px` con sombra dura de texto y tablas/formularios visuales antiguos). Esto hace que el sistema se perciba anticuado a pesar de tener buena arquitectura funcional.
- **Objetivo:**
  Elevar el diseño de **todas las pantallas del sistema** a una estética **moderna, limpia y profesional (nivel aplicación corporativa / SaaS institucional)**, **manteniendo exactamente los colores institucionales actuales** del Poder Judicial de Jujuy (`#006f99`, `#005777`, `#014760`, `#dceef7`, `#f8fcfe`, `#eaf5fa`, `#c5142d`) y el soporte para tema claro y nocturno (`data-theme="dark"`).
- **Fuera de alcance (explícito):**
  - No se cambian rutas, lógica Java, permisos, textos funcionales ni base de datos.
  - No se cambia la paleta de colores institucionales.
  - No se modifica la app Android nativa / WebView (solo vistas web administrativas con `admin.css`; se verifica no romperlas).
  - No se altera la funcionalidad de Pantalla Completa de Equipos (`SPEC-001`).

---

## 2. Contratos de Diseño Visual y UX

### 2.1 Paleta Institucional Intacta (Refinamiento de Transparencias y Bordes)
- **Colores primarios intactos:** `#006f99` (azul institucional), `#005777` (hover), `#014760` (texto destacado), `#dceef7` (fondo general suave), `#f8fcfe` / `#ffffff` (superficies de tarjetas), `#c5142d` (alertas).
- **Líneas delicadas (Hairlines):** Reemplazar bordes rígidos por trazos sutiles de `1px` con baja opacidad (`rgba(1, 71, 96, 0.12)` en tarjetas/divisores y `rgba(1, 71, 96, 0.20)` en inputs), logrando separación limpia sin ruido visual.

### 2.2 Geometría Moderna y Elevación Sutil
- Eliminar el forzado global `border-radius: 0 !important`.
- Sistema consistente de radios:
  - Contenedores, paneles, tarjetas KPI y tablas: **`12px`**.
  - Botones, inputs, selects y enlaces del menú lateral: **`8px`**.
  - Badges de estado y píldoras de conteo: **`999px`** (píldoras suaves con borde fino translúcido).
- Sombras ultrasuaves de doble capa (`0 1px 2px rgba(1, 71, 96, 0.04), 0 6px 16px rgba(1, 71, 96, 0.06)`) en lugar de bloques oscuros pesados.

### 2.3 Cabecera Institucional Estilizada y Más Compacta
- Mantener el azul institucional `#006f99` y la identidad *"Poder Judicial de la Provincia de Jujuy"*, pero estilizada:
  - Reducir la altura total de la cabecera (de `117px` a `~88px`), eliminando la sombra de texto pesada (`text-shadow`) y dando aire limpio a la navegación superior.
  - Separador inferior ultrafino de `1px`.

### 2.4 Barra Lateral (Sidebar) Limpia y Profesional
- Quitar los recuadros duros (`border: 1px solid`) alrededor de cada enlace del menú lateral.
- Enlaces limpios con fondo transparente en reposo, fondo celeste translúcido al pasar el mouse y estado activo elegante con barra lateral fina o píldora azul `#006f99` con texto blanco.
- Títulos de sección discretos (`11px`, uppercase, tracking sutil, menor opacidad) y pie de usuario minimalista.

### 2.5 Tarjetas, Tablas, Formularios y Botones
- **Tarjetas KPI (`.metric-card`):** Superficie blanca/clara `#ffffff` / `#f8fcfe`, borde delicado de `1px`, acento superior o lateral sutil de `3px`, tipografía numérica nítida (`tabular-nums`) y transición suave al hover.
- **Tablas (`.responsive-table`, `table`):** Encabezados limpios y sobrios, divisores horizontales muy finos, padding aireado (`12px 14px`) y hover suave en filas.
- **Formularios (`input`, `select`, `textarea`):** Fondo blanco limpio, borde delicado de `1px`, radio `8px` y anillo de foco moderno (`0 0 0 3px rgba(0, 111, 153, 0.16)`).
- **Botones (`.primary-action`, `.secondary-action`, `.danger-action`):** Radio `8px`, tipografía `600/700`, transiciones suaves (`0.15s ease`) y contraste limpio.

---

## 3. Archivos a Crear / Modificar

- `src/main/resources/static/css/admin.css` — Nueva capa final de modernización visual institucional (líneas delicadas, radios consistentes, sidebar moderno, cabecera estilizada, tarjetas/tablas/inputs pulidos, modo claro y nocturno).
- `docs/arquitectura_visual.md` — Actualizar los principios de esquinas cuadradas a geometría moderna con líneas delicadas (manteniendo la paleta institucional).

---

## 4. Criterios de Aceptación y Verificación

- [ ] Se conservan exactamente los colores institucionales (`#006f99`, `#005777`, `#dceef7`, `#f8fcfe`, `#c5142d`).
- [ ] Todas las pantallas administrativas (`/admin`, `/admin/equipos`, `/admin/stock`, `/admin/tareas`, `/admin/actas`, `/admin/usuarios`, `/admin/reportes`) muestran bordes delicados, radios modernos (`8px`/`12px`/`999px`) y sombras suaves.
- [ ] El menú lateral (Sidebar) ya no muestra cajas cuadradas alrededor de cada opción y resalta limpiamente el módulo activo.
- [ ] La cabecera institucional es más proporcionada y elegante, sin sombras de texto pesadas.
- [ ] El modo pantalla completa de `/admin/equipos` (`SPEC-001`) y el tema nocturno (`data-theme="dark"`) siguen funcionando sin desajustes.
- [ ] `sh ./mvnw --batch-mode test` finaliza en `BUILD SUCCESS`.
