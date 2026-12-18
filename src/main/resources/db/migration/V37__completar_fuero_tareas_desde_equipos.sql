-- SPEC-016: Completa de forma idempotente el fuero de tareas ya vinculadas a un equipo real
-- cuando solicitante_fuero esta vacio o figura como 'Sin fuero informado'.

UPDATE tareas_tecnicas
SET solicitante_fuero = (
    SELECT e.fuero
    FROM equipos e
    WHERE e.id = tareas_tecnicas.equipo_id
)
WHERE equipo_id IS NOT NULL
  AND (
      solicitante_fuero IS NULL
      OR TRIM(solicitante_fuero) = ''
      OR LOWER(TRIM(solicitante_fuero)) IN ('sin fuero informado', 'sin fuero')
  )
  AND EXISTS (
      SELECT 1
      FROM equipos e
      WHERE e.id = tareas_tecnicas.equipo_id
        AND e.fuero IS NOT NULL
        AND TRIM(e.fuero) <> ''
        AND LOWER(TRIM(e.fuero)) NOT IN ('sin fuero informado', 'sin fuero')
  );
