-- Archivar documentos de firma ya terminados: salen del listado principal sin borrarse ni
-- alterar su estado legal ni su evidencia.
ALTER TABLE documentos_firma ADD COLUMN archivado BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE documentos_firma ADD COLUMN archivado_en TIMESTAMP NULL;
