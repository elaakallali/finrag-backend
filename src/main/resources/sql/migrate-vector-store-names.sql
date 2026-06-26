-- Migration: noms avec tiret non supportés par Spring AI PgVectorStore
ALTER TABLE IF EXISTS "fin-report" RENAME TO fin_report;
ALTER TABLE IF EXISTS "fin-regulation" RENAME TO fin_regulation;
