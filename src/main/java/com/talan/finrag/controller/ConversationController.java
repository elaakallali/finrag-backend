package com.talan.finrag.controller;

import com.talan.finrag.dto.ChatMessageDto;
import com.talan.finrag.dto.ChatStreamEvent;
import com.talan.finrag.dto.ConversationDto;
import com.talan.finrag.dto.IngestionResponseDto;
import com.talan.finrag.dto.RagQueryResponseDto;
import com.talan.finrag.service.IConversationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/conversations")
@RequiredArgsConstructor
public class ConversationController {

    private final IConversationService conversationService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ConversationDto create(@RequestParam(required = false) String title) {
        return conversationService.create(title);
    }

    @GetMapping
    public List<ConversationDto> list() {
        return conversationService.list();
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        conversationService.delete(id);
    }

    @GetMapping("/{id}/messages")
    public List<ChatMessageDto> getMessages(@PathVariable UUID id) {
        return conversationService.getMessages(id);
    }

    @PostMapping("/{id}/ask")
    public RagQueryResponseDto ask(
            @PathVariable UUID id,
            @RequestParam String question
    ) {
        return conversationService.ask(id, question);
    }

    /** Chat SSE : token -> sources -> done. */
    @PostMapping(value = "/{id}/ask/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<ChatStreamEvent>> askStream(
            @PathVariable UUID id,
            @RequestParam String question
    ) {
        return conversationService.askStream(id, question)
                .map(event -> ServerSentEvent.<ChatStreamEvent>builder()
                        .event(event.type())
                        .data(event)
                        .build());
    }

    @PostMapping("/{id}/upload")
    public ResponseEntity<IngestionResponseDto> upload(
            @PathVariable UUID id,
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "TABLE_AWARE") String strategy,
            @RequestParam(required = false) Integer chunkSize,
            @RequestParam(required = false) Integer overlap
    ) {
        IngestionResponseDto response = conversationService.upload(id, file, strategy, chunkSize, overlap);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(response);
    }
}
