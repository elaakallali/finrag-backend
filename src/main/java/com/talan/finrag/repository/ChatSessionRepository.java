package com.talan.finrag.repository;

import com.talan.finrag.model.ChatConversation;
import com.talan.finrag.model.ChatMessage;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
@RequiredArgsConstructor
public class ChatSessionRepository {

    private final JdbcTemplate jdbcTemplate;

    @PostConstruct
    void initializeTables() {
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS chat_conversation (
                    id BIGSERIAL PRIMARY KEY,
                    title TEXT NOT NULL,
                    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
                )
                """);

        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS chat_message (
                    id BIGSERIAL PRIMARY KEY,
                    conversation_id BIGINT NOT NULL REFERENCES chat_conversation(id) ON DELETE CASCADE,
                    role TEXT NOT NULL,
                    content TEXT NOT NULL,
                    sources_json TEXT,
                    top_k INTEGER,
                    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
                )
                """);
    }

    public ChatConversation createConversation(String title) {
        return jdbcTemplate.queryForObject("""
                        INSERT INTO chat_conversation (title)
                        VALUES (?)
                        RETURNING id,
                                  title,
                                  NULL AS last_message_preview,
                                  created_at,
                                  updated_at
                        """,
                (rs, rowNum) -> new ChatConversation(
                        rs.getLong("id"),
                        rs.getString("title"),
                        rs.getString("last_message_preview"),
                        rs.getTimestamp("created_at").toLocalDateTime(),
                        rs.getTimestamp("updated_at").toLocalDateTime()
                ),
                title
        );
    }

    public List<ChatConversation> findAllConversations() {
        return jdbcTemplate.query("""
                        SELECT c.id,
                               c.title,
                               (
                                   SELECT m.content
                                   FROM chat_message m
                                   WHERE m.conversation_id = c.id
                                   ORDER BY m.created_at DESC, m.id DESC
                                   LIMIT 1
                               ) AS last_message_preview,
                               c.created_at,
                               c.updated_at
                        FROM chat_conversation c
                        ORDER BY c.updated_at DESC, c.id DESC
                        """,
                (rs, rowNum) -> new ChatConversation(
                        rs.getLong("id"),
                        rs.getString("title"),
                        rs.getString("last_message_preview"),
                        rs.getTimestamp("created_at").toLocalDateTime(),
                        rs.getTimestamp("updated_at").toLocalDateTime()
                )
        );
    }

    public boolean conversationExists(Long conversationId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM chat_conversation WHERE id = ?",
                Integer.class,
                conversationId
        );
        return count != null && count > 0;
    }

    public void updateConversationTitle(Long conversationId, String title) {
        jdbcTemplate.update("""
                        UPDATE chat_conversation
                        SET title = ?,
                            updated_at = CURRENT_TIMESTAMP
                        WHERE id = ?
                        """,
                title,
                conversationId
        );
    }

    public ChatMessage createMessage(
            Long conversationId,
            String role,
            String content,
            String sourcesJson,
            Integer topK
    ) {
        ChatMessage message = jdbcTemplate.queryForObject("""
                        INSERT INTO chat_message (
                            conversation_id,
                            role,
                            content,
                            sources_json,
                            top_k
                        )
                        VALUES (?, ?, ?, ?, ?)
                        RETURNING id,
                                  conversation_id,
                                  role,
                                  content,
                                  sources_json,
                                  top_k,
                                  created_at
                        """,
                (rs, rowNum) -> new ChatMessage(
                        rs.getLong("id"),
                        rs.getLong("conversation_id"),
                        rs.getString("role"),
                        rs.getString("content"),
                        rs.getString("sources_json"),
                        (Integer) rs.getObject("top_k"),
                        rs.getTimestamp("created_at").toLocalDateTime()
                ),
                conversationId,
                role,
                content,
                sourcesJson,
                topK
        );

        jdbcTemplate.update("""
                        UPDATE chat_conversation
                        SET updated_at = CURRENT_TIMESTAMP
                        WHERE id = ?
                        """,
                conversationId
        );
        return message;
    }

    public List<ChatMessage> findMessagesByConversation(Long conversationId) {
        return jdbcTemplate.query("""
                        SELECT id,
                               conversation_id,
                               role,
                               content,
                               sources_json,
                               top_k,
                               created_at
                        FROM chat_message
                        WHERE conversation_id = ?
                        ORDER BY created_at ASC, id ASC
                        """,
                (rs, rowNum) -> new ChatMessage(
                        rs.getLong("id"),
                        rs.getLong("conversation_id"),
                        rs.getString("role"),
                        rs.getString("content"),
                        rs.getString("sources_json"),
                        (Integer) rs.getObject("top_k"),
                        rs.getTimestamp("created_at").toLocalDateTime()
                ),
                conversationId
        );
    }

    public List<ChatMessage> findRecentMessages(Long conversationId, int limit) {
        return jdbcTemplate.query("""
                        SELECT id,
                               conversation_id,
                               role,
                               content,
                               sources_json,
                               top_k,
                               created_at
                        FROM chat_message
                        WHERE conversation_id = ?
                        ORDER BY created_at DESC, id DESC
                        LIMIT ?
                        """,
                (rs, rowNum) -> new ChatMessage(
                        rs.getLong("id"),
                        rs.getLong("conversation_id"),
                        rs.getString("role"),
                        rs.getString("content"),
                        rs.getString("sources_json"),
                        (Integer) rs.getObject("top_k"),
                        rs.getTimestamp("created_at").toLocalDateTime()
                ),
                conversationId,
                limit
        );
    }

    public void deleteConversation(Long conversationId) {
        jdbcTemplate.update("DELETE FROM chat_conversation WHERE id = ?", conversationId);
    }
}
