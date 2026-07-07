package com.talan.finrag.repository;

import com.talan.finrag.dto.IngestionHistoryDto;
import jakarta.annotation.PostConstruct;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
public class IngestionHistoryRepository {

    // Whitelist : seule une colonne connue peut atterrir dans un ORDER BY (le nom de colonne
    // ne peut pas être paramétré avec un `?` JDBC, donc on ne fait jamais confiance à l'entrée brute).
    private static final Map<String, String> SORTABLE_COLUMNS = Map.of(
            "documentName", "document_name",
            "regulationType", "regulation_type",
            "strategy", "strategy",
            "chunkCount", "chunk_count",
            "success", "success",
            "createdAt", "created_at"
    );

    private final JdbcTemplate jdbcTemplate;

    public IngestionHistoryRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public record IngestionHistoryRecord(Long id, String documentName, String filePath) {}

    @PostConstruct
    public void createTableIfNotExists() {
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS ingestion_history (
                    id BIGSERIAL PRIMARY KEY,
                    document_name VARCHAR(500) NOT NULL,
                    regulation_type VARCHAR(100),
                    strategy VARCHAR(100),
                    chunk_count INTEGER NOT NULL DEFAULT 0,
                    success BOOLEAN NOT NULL,
                    error_message TEXT,
                    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
                )
                """);
        jdbcTemplate.execute("ALTER TABLE ingestion_history ADD COLUMN IF NOT EXISTS file_path VARCHAR(1000)");
    }

    public Long insert(String documentName, String regulationType, String strategy,
                        int chunkCount, boolean success, String errorMessage, String filePath) {
        return jdbcTemplate.queryForObject("""
                INSERT INTO ingestion_history
                    (document_name, regulation_type, strategy, chunk_count, success, error_message, file_path)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                RETURNING id
                """,
                Long.class,
                documentName, regulationType, strategy, chunkCount, success, errorMessage, filePath);
    }

    public record Page(List<IngestionHistoryDto> content, long totalElements) {}

    public Page findPage(String search, String sortBy, String sortDir, int page, int size) {
        String column = SORTABLE_COLUMNS.getOrDefault(sortBy, "created_at");
        String direction = "asc".equalsIgnoreCase(sortDir) ? "ASC" : "DESC";
        int safeSize = Math.max(1, size);
        int safePage = Math.max(0, page);

        StringBuilder where = new StringBuilder();
        List<Object> params = new ArrayList<>();
        if (search != null && !search.isBlank()) {
            where.append(" WHERE document_name ILIKE ? OR regulation_type ILIKE ? OR strategy ILIKE ?");
            String pattern = "%" + search.trim() + "%";
            params.add(pattern);
            params.add(pattern);
            params.add(pattern);
        }

        Long totalElements = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ingestion_history" + where, Long.class, params.toArray());

        String sql = "SELECT id, document_name, regulation_type, strategy, chunk_count, success, error_message, created_at " +
                "FROM ingestion_history" + where +
                " ORDER BY " + column + " " + direction +
                " LIMIT ? OFFSET ?";
        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(safeSize);
        pageParams.add(safePage * safeSize);

        List<IngestionHistoryDto> content = jdbcTemplate.query(
                sql,
                (rs, rowNum) -> new IngestionHistoryDto(
                        rs.getLong("id"),
                        rs.getString("document_name"),
                        rs.getString("regulation_type"),
                        rs.getString("strategy"),
                        rs.getInt("chunk_count"),
                        rs.getBoolean("success"),
                        rs.getString("error_message"),
                        rs.getTimestamp("created_at").toInstant()
                ),
                pageParams.toArray()
        );

        return new Page(content, totalElements == null ? 0 : totalElements);
    }

    public Optional<IngestionHistoryRecord> findById(Long id) {
        return jdbcTemplate.query(
                "SELECT id, document_name, file_path FROM ingestion_history WHERE id = ?",
                (rs, rowNum) -> new IngestionHistoryRecord(
                        rs.getLong("id"),
                        rs.getString("document_name"),
                        rs.getString("file_path")
                ),
                id
        ).stream().findFirst();
    }

    public boolean deleteById(Long id) {
        return jdbcTemplate.update("DELETE FROM ingestion_history WHERE id = ?", id) > 0;
    }
}
