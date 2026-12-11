-- =========================================================================
-- V35: Base de Conocimiento y Soluciones del Taller (SPEC-013)
-- Almacena problemas frecuentes y sus soluciones paso a paso
-- =========================================================================

CREATE TABLE IF NOT EXISTS base_conocimiento_soluciones (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    titulo VARCHAR(180) NOT NULL,
    categoria VARCHAR(40) NOT NULL DEFAULT 'OTROS',
    sintoma VARCHAR(1000) NOT NULL,
    solucion VARCHAR(3000) NOT NULL,
    etiquetas VARCHAR(300) NULL,
    tarea_origen_id BIGINT NULL,
    creado_por VARCHAR(120) NOT NULL,
    actualizado_por VARCHAR(120) NULL,
    veces_util INT NOT NULL DEFAULT 0,
    creado_en TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    actualizado_en TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_soluciones_categoria (categoria),
    INDEX idx_soluciones_tarea_origen (tarea_origen_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
