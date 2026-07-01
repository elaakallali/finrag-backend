package com.talan.finrag.repository;

import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.model.IngestionHistory;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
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
                    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
                )
                """);
    }

    public void save(String documentName,
                     DocumentType documentType,
                     int chunkCount,
                     String strategy,
                     Integer maxTokens,
                     Integer overlapTokens,
                     boolean dynamicMode) {
        jdbcTemplate.update("""
                        INSERT INTO ingestion_history (
                            document_name,
                            document_type,
                            chunk_count,
                            strategy,
                            max_tokens,
                            overlap_tokens,
                            dynamic_mode
                        ) VALUES (?, ?, ?, ?, ?, ?, ?)
                        """,
                documentName,
                documentType.getValue(),
                chunkCount,
                strategy,
                maxTokens,
                overlapTokens,
                dynamicMode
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
                        rs.getTimestamp("created_at").toLocalDateTime()
                ),
                documentType.getValue()
        );
    }
}
