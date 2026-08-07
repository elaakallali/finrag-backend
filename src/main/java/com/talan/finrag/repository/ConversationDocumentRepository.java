package com.talan.finrag.repository;

import com.talan.finrag.entity.ConversationDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ConversationDocumentRepository extends JpaRepository<ConversationDocument, Long> {

    List<ConversationDocument> findByConversationIdOrderByAddedAt(UUID conversationId);
}
