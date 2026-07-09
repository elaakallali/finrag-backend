-- Migration : colonne file_data de oid vers bytea (PostgreSQL + Hibernate 6)
-- A executer une seule fois si l'erreur "oid but expression is of type bytea" apparait.
--
-- docker exec pgvector psql -U postgres -d ragdb -f /path/to/this/file.sql

ALTER TABLE document_ingestion
    ALTER COLUMN file_data TYPE bytea
    USING CASE
        WHEN file_data IS NULL THEN NULL
        ELSE lo_get(file_data)
    END;
