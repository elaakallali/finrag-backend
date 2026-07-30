package com.talan.finrag.repository;

import com.talan.finrag.model.SearchHistory;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
@RequiredArgsConstructor
public class SearchHistoryRepository {

    private final JdbcTemplate jdbcTemplate;

    @PostConstruct
    void initializeTable() {
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS search_history (
                    id BIGSERIAL PRIMARY KEY,
                    question TEXT NOT NULL,
                    answer TEXT NOT NULL,
                    sources_json TEXT NOT NULL,
                    top_k INTEGER,
                    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
                )
                """);
    }

    public void save(String question, String answer, String sourcesJson, Integer topK) {
        saveAndReturn(question, answer, sourcesJson, topK);
    }

    public SearchHistory saveAndReturn(String question, String answer, String sourcesJson, Integer topK) {
        return jdbcTemplate.queryForObject("""
                        INSERT INTO search_history (
                            question,
                            answer,
                            sources_json,
                            top_k
                        ) VALUES (?, ?, ?, ?)
                        RETURNING id,
                                  question,
                                  answer,
                                  sources_json,
                                  top_k,
                                  created_at
                        """,
                (rs, rowNum) -> new SearchHistory(
                        rs.getLong("id"),
                        rs.getString("question"),
                        rs.getString("answer"),
                        rs.getString("sources_json"),
                        (Integer) rs.getObject("top_k"),
                        rs.getTimestamp("created_at").toLocalDateTime()
                ),
                question,
                answer,
                sourcesJson,
                topK
        );
    }

    public List<SearchHistory> findAll() {
        return jdbcTemplate.query("""
                        SELECT id,
                               question,
                               answer,
                               sources_json,
                               top_k,
                               created_at
                        FROM search_history
                        ORDER BY created_at DESC, id DESC
                        """,
                (rs, rowNum) -> new SearchHistory(
                        rs.getLong("id"),
                        rs.getString("question"),
                        rs.getString("answer"),
                        rs.getString("sources_json"),
                        (Integer) rs.getObject("top_k"),
                        rs.getTimestamp("created_at").toLocalDateTime()
                )
        );
    }

    public List<SearchHistory> findRecent(int limit) {
        return jdbcTemplate.query("""
                        SELECT id,
                               question,
                               answer,
                               sources_json,
                               top_k,
                               created_at
                        FROM search_history
                        ORDER BY created_at DESC, id DESC
                        LIMIT ?
                        """,
                (rs, rowNum) -> new SearchHistory(
                        rs.getLong("id"),
                        rs.getString("question"),
                        rs.getString("answer"),
                        rs.getString("sources_json"),
                        (Integer) rs.getObject("top_k"),
                        rs.getTimestamp("created_at").toLocalDateTime()
                ),
                limit
        );
    }

    public void deleteById(Long id) {
        jdbcTemplate.update("DELETE FROM search_history WHERE id = ?", id);
    }

    public void deleteAll() {
        jdbcTemplate.update("DELETE FROM search_history");
    }
}
