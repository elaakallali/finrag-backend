package com.talan.finrag.service;

import com.talan.finrag.dto.ChatStreamEvent;
import com.talan.finrag.dto.RagQueryResponseDto;
import reactor.core.publisher.Flux;

import java.util.UUID;

public interface IRagQueryService {

    /** Ancien endpoint /api/rag/ask (tous les docs). */
    RagQueryResponseDto ask(String question);

    /** Chat d'une conversation (reports filtrés + regulations globales). */
    RagQueryResponseDto ask(String question, UUID conversationId);

    /**
     * Streaming LLM pour une conversation.
     * Emmet : sources, puis plusieurs token, (sans done — gere par ConversationService).
     */
    Flux<ChatStreamEvent> askStream(String question, UUID conversationId);
}
