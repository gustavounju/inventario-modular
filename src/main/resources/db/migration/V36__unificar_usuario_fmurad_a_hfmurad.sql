-- SPEC-015: Migracion idempotente de tareas y registros asociados al usuario inexistente 'fmurad'
-- (y variantes de texto de 'Hector Farid Murad') hacia el usuario real de Active Directory 'hfmurad'.

UPDATE tareas_tecnicas
SET responsable = 'hfmurad'
WHERE responsable IS NOT NULL
  AND LOWER(TRIM(responsable)) IN ('fmurad', 'hector farid murad', 'héctor farid murad', 'farid murad');

UPDATE tareas_tecnicas
SET creado_por = 'hfmurad'
WHERE creado_por IS NOT NULL
  AND LOWER(TRIM(creado_por)) IN ('fmurad', 'hector farid murad', 'héctor farid murad', 'farid murad');

UPDATE tareas_tecnicas
SET solicitante_username = 'hfmurad',
    solicitante_nombre = CASE
        WHEN solicitante_nombre IS NULL
          OR TRIM(solicitante_nombre) = ''
          OR LOWER(TRIM(solicitante_nombre)) IN ('fmurad', 'hfmurad')
        THEN 'Hector Farid Murad'
        ELSE solicitante_nombre
    END
WHERE solicitante_username IS NOT NULL
  AND LOWER(TRIM(solicitante_username)) = 'fmurad';

UPDATE tareas_tecnicas
SET solicitante_nombre = 'Hector Farid Murad'
WHERE solicitante_nombre IS NOT NULL
  AND LOWER(TRIM(solicitante_nombre)) = 'fmurad';

UPDATE tareas_tecnicas_comentarios
SET autor = 'hfmurad'
WHERE autor IS NOT NULL
  AND LOWER(TRIM(autor)) IN ('fmurad', 'hector farid murad', 'héctor farid murad', 'farid murad');

UPDATE tareas_avisos
SET autor = 'hfmurad'
WHERE autor IS NOT NULL
  AND LOWER(TRIM(autor)) = 'fmurad';

UPDATE tareas_avisos
SET destinatario_username = 'hfmurad'
WHERE destinatario_username IS NOT NULL
  AND LOWER(TRIM(destinatario_username)) = 'fmurad';

UPDATE base_conocimiento_soluciones
SET creado_por = 'hfmurad'
WHERE creado_por IS NOT NULL
  AND LOWER(TRIM(creado_por)) = 'fmurad';

UPDATE usuarios
SET nombre_visible = 'Hector Farid Murad'
WHERE LOWER(TRIM(username)) = 'hfmurad'
  AND (nombre_visible IS NULL OR TRIM(nombre_visible) = '' OR LOWER(TRIM(nombre_visible)) IN ('hfmurad', 'fmurad'));
