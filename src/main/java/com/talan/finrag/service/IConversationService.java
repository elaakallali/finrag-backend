package com.talan.finrag.service;

import com.talan.finrag.dto.ChatMessageDto;
import com.talan.finrag.dto.ChatStreamEvent;
import com.talan.finrag.dto.ConversationDto;
import com.talan.finrag.dto.IngestionResponseDto;
import com.talan.finrag.dto.RagQueryResponseDto;
import org.springframework.web.multipart.MultipartFile;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface IConversationService {

    Mono<ConversationDto> create(String title);

    Flux<ConversationDto> list();

    Flux<ChatMessageDto> getMessages(UUID conversationId);

    Mono<RagQueryResponseDto> ask(UUID conversationId, String question);

    Flux<ChatStreamEvent> askStream(UUID conversationId, String question);

    /** Upload multipart : reste bloquant (plus simple avec MVC). */
    IngestionResponseDto upload(
            UUID conversationId,
            MultipartFile file,
            String strategy,
            Integer chunkSize,
            Integer overlap
    );
}
