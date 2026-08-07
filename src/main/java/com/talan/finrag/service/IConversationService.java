package com.talan.finrag.service;

import com.talan.finrag.dto.ChatMessageDto;
import com.talan.finrag.dto.ConversationHistoryDto;
import com.talan.finrag.dto.ConversationSummaryDto;

import java.util.List;
import java.util.UUID;

public interface IConversationService {

    /**
     * Si conversationId est null, crée une nouvelle conversation. Sinon, vérifie qu'elle existe
     * et réutilise son id. Dans les deux cas, attache le document donné à la conversation.
     */
    UUID getOrCreateForDocument(UUID conversationId, String documentName);

    List<ChatMessageDto> getHistory(UUID conversationId);

    void appendMessage(UUID conversationId, String role, String content);

    ConversationHistoryDto getConversation(UUID conversationId);

    /**
     * Toutes les conversations, la plus récente en premier — pour la barre latérale façon
     * ChatGPT/Claude.
     */
    List<ConversationSummaryDto> listConversations();
}