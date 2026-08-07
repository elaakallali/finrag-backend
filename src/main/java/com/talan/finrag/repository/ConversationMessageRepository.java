package com.talan.finrag.repository;

import com.talan.finrag.entity.ConversationMessage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ConversationMessageRepository extends JpaRepository<ConversationMessage, Long> {

    List<ConversationMessage> findByConversationIdOrderById(UUID conversationId);

    Optional<ConversationMessage> findFirstByConversationIdAndRoleOrderById(UUID conversationId, String role);
}
