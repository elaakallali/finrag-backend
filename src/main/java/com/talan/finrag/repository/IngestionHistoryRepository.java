package com.talan.finrag.repository;

import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.model.IngestionHistory;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
@RequiredArgsConstructor
public class IngestionHistoryRepository {

    private final JdbcTemplate jdbcTemplate;

    @PostConstruct
    void initializeTable() {
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS ingestion_history (
                    id BIGSERIAL PRIMARY KEY,
                    document_name VARCHAR(512) NOT NULL,
                    document_type VARCHAR(64) NOT NULL,
                    chunk_count INTEGER NOT NULL,
                    strategy VARCHAR(128),
                    max_tokens INTEGER,
                    overlap_tokens INTEGER,
                    dynamic_mode BOOLEAN NOT NULL DEFAULT FALSE,
                    ingestion_key VARCHAR(128),
                    stored_file_path VARCHAR(1024),
                    stored_content_type VARCHAR(255),
                    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
                )
                """);

        jdbcTemplate.execute("ALTER TABLE ingestion_history ADD COLUMN IF NOT EXISTS ingestion_key VARCHAR(128)");
        jdbcTemplate.execute("ALTER TABLE ingestion_history ADD COLUMN IF NOT EXISTS stored_file_path VARCHAR(1024)");
        jdbcTemplate.execute("ALTER TABLE ingestion_history ADD COLUMN IF NOT EXISTS stored_content_type VARCHAR(255)");
    }

    public void save(String documentName,
                     DocumentType documentType,
                     int chunkCount,
                     String strategy,
                     Integer maxTokens,
                     Integer overlapTokens,
                     boolean dynamicMode,
                     String ingestionKey,
                     String storedFilePath,
                     String storedContentType) {
        jdbcTemplate.update("""
                        INSERT INTO ingestion_history (
                            document_name,
                            document_type,
                            chunk_count,
                            strategy,
                            max_tokens,
                            overlap_tokens,
                            dynamic_mode,
                            ingestion_key,
                            stored_file_path,
                            stored_content_type
                        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                documentName,
                documentType.getValue(),
                chunkCount,
                strategy,
                maxTokens,
                overlapTokens,
                dynamicMode,
                ingestionKey,
                storedFilePath,
                storedContentType
        );
    }

    public List<IngestionHistory> findByDocumentType(DocumentType documentType) {
        return jdbcTemplate.query("""
                        SELECT id,
                               document_name,
                               document_type,
                               chunk_count,
                               strategy,
                               max_tokens,
                               overlap_tokens,
                               dynamic_mode,
                               ingestion_key,
                               stored_file_path,
                               stored_content_type,
                               created_at
                        FROM ingestion_history
                        WHERE document_type = ?
                        ORDER BY created_at DESC, id DESC
                        """,
                (rs, rowNum) -> new IngestionHistory(
                        rs.getLong("id"),
                        rs.getString("document_name"),
                        rs.getString("document_type"),
                        rs.getInt("chunk_count"),
                        rs.getString("strategy"),
                        (Integer) rs.getObject("max_tokens"),
                        (Integer) rs.getObject("overlap_tokens"),
                        rs.getBoolean("dynamic_mode"),
                        rs.getString("ingestion_key"),
                        rs.getString("stored_file_path"),
                        rs.getString("stored_content_type"),
                        rs.getTimestamp("created_at").toLocalDateTime()
                ),
                documentType.getValue()
        );
    }

    public IngestionHistory findByIdAndDocumentType(Long id, DocumentType documentType) {
        List<IngestionHistory> histories = jdbcTemplate.query("""
                        SELECT id,
                               document_name,
                               document_type,
                               chunk_count,
                               strategy,
                               max_tokens,
                               overlap_tokens,
                               dynamic_mode,
                               ingestion_key,
                               stored_file_path,
                               stored_content_type,
                               created_at
                        FROM ingestion_history
                        WHERE id = ? AND document_type = ?
                        """,
                (rs, rowNum) -> new IngestionHistory(
                        rs.getLong("id"),
                        rs.getString("document_name"),
                        rs.getString("document_type"),
                        rs.getInt("chunk_count"),
                        rs.getString("strategy"),
                        (Integer) rs.getObject("max_tokens"),
                        (Integer) rs.getObject("overlap_tokens"),
                        rs.getBoolean("dynamic_mode"),
                        rs.getString("ingestion_key"),
                        rs.getString("stored_file_path"),
                        rs.getString("stored_content_type"),
                        rs.getTimestamp("created_at").toLocalDateTime()
                ),
                id,
                documentType.getValue()
        );

        return histories.isEmpty() ? null : histories.get(0);
    }

    public void deleteByIdAndDocumentType(Long id, DocumentType documentType) {
        jdbcTemplate.update("""
                        DELETE FROM ingestion_history
                        WHERE id = ? AND document_type = ?
                        """,
                id,
                documentType.getValue()
        );
    }
}
