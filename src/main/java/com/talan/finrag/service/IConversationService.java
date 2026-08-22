package com.talan.finrag.service;

import com.talan.finrag.dto.ChatMessageDto;
import com.talan.finrag.dto.ChatStreamEvent;
import com.talan.finrag.dto.ConversationDto;
import com.talan.finrag.dto.IngestionResponseDto;
import com.talan.finrag.dto.RagQueryResponseDto;
import org.springframework.web.multipart.MultipartFile;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.UUID;

public interface IConversationService {

    ConversationDto create(String title);

    List<ConversationDto> list();

    List<ChatMessageDto> getMessages(UUID conversationId);

    RagQueryResponseDto ask(UUID conversationId, String question);

    /** Stream SSE uniquement (réactif). */
    Flux<ChatStreamEvent> askStream(UUID conversationId, String question);

    IngestionResponseDto upload(
            UUID conversationId,
            MultipartFile file,
            String strategy,
            Integer chunkSize,
            Integer overlap
    );

    void delete(UUID conversationId);
}
