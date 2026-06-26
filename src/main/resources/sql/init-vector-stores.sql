CREATE EXTENSION IF NOT EXISTS vector;
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

CREATE TABLE IF NOT EXISTS fin_report (
    id        UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    content   TEXT,
    metadata  JSON,
    embedding VECTOR(768)
);

CREATE INDEX IF NOT EXISTS fin_report_vector_idx
    ON fin_report USING hnsw (embedding vector_cosine_ops);

CREATE TABLE IF NOT EXISTS fin_regulation (
    id        UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    content   TEXT,
    metadata  JSON,
    embedding VECTOR(768)
);

CREATE INDEX IF NOT EXISTS fin_regulation_vector_idx
    ON fin_regulation USING hnsw (embedding vector_cosine_ops);
