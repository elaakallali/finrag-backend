package com.talan.finrag.repository;

import com.talan.finrag.dto.ChatMessageDto;
import jakarta.annotation.PostConstruct;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public class ConversationRepository {

    private final JdbcTemplate jdbcTemplate;

    public ConversationRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @PostConstruct
    public void createTableIfNotExists() {
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS conversation (
                    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
                )
                """);
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS conversation_document (
                    id BIGSERIAL PRIMARY KEY,
                    conversation_id UUID NOT NULL REFERENCES conversation(id),
                    document_name VARCHAR(500) NOT NULL,
                    added_at TIMESTAMPTZ NOT NULL DEFAULT now()
                )
                """);
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS conversation_message (
                    id BIGSERIAL PRIMARY KEY,
                    conversation_id UUID NOT NULL REFERENCES conversation(id),
                    role VARCHAR(20) NOT NULL,
                    content TEXT NOT NULL,
                    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
                )
                """);
    }

    public UUID createConversation() {
        return jdbcTemplate.queryForObject("INSERT INTO conversation DEFAULT VALUES RETURNING id", UUID.class);
    }

    public boolean exists(UUID conversationId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM conversation WHERE id = ?", Integer.class, conversationId);
        return count != null && count > 0;
    }

    public void addDocument(UUID conversationId, String documentName) {
        jdbcTemplate.update(
                "INSERT INTO conversation_document (conversation_id, document_name) VALUES (?, ?)",
                conversationId, documentName);
    }

    public List<String> getDocuments(UUID conversationId) {
        return jdbcTemplate.queryForList(
                "SELECT document_name FROM conversation_document WHERE conversation_id = ? ORDER BY added_at",
                String.class, conversationId);
    }

    public void addMessage(UUID conversationId, String role, String content) {
        jdbcTemplate.update(
                "INSERT INTO conversation_message (conversation_id, role, content) VALUES (?, ?, ?)",
                conversationId, role, content);
    }

    public List<ChatMessageDto> getMessages(UUID conversationId) {
        return jdbcTemplate.query(
                "SELECT role, content, created_at FROM conversation_message WHERE conversation_id = ? ORDER BY id",
                (rs, rowNum) -> new ChatMessageDto(
                        rs.getString("role"),
                        rs.getString("content"),
                        rs.getTimestamp("created_at").toInstant()
                ),
                conversationId);
    }
}