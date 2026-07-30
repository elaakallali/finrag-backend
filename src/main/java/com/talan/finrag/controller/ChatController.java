package com.talan.finrag.controller;

import com.talan.finrag.dto.ChatConversationDto;
import com.talan.finrag.dto.ChatMessageDto;
import com.talan.finrag.dto.ReportAnswerResponseDto;
import com.talan.finrag.dto.SearchAnswerStreamEventDto;
import com.talan.finrag.service.IChatSessionService;
import com.talan.finrag.service.IReportQaService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

import java.util.List;

@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
public class ChatController {

    private final IChatSessionService chatSessionService;
    private final IReportQaService reportQaService;

    @PostMapping("/conversations")
    public ResponseEntity<ChatConversationDto> createConversation(
            @RequestParam(required = false) String title
    ) {
        return ResponseEntity.ok(chatSessionService.createConversation(title));
    }

    @GetMapping("/conversations")
    public ResponseEntity<List<ChatConversationDto>> getConversations() {
        return ResponseEntity.ok(chatSessionService.getConversations());
    }

    @GetMapping("/conversations/{conversationId}/messages")
    public ResponseEntity<List<ChatMessageDto>> getMessages(@PathVariable Long conversationId) {
        return ResponseEntity.ok(chatSessionService.getMessages(conversationId));
    }

    @DeleteMapping("/conversations/{conversationId}")
    public ResponseEntity<Void> deleteConversation(@PathVariable Long conversationId) {
        chatSessionService.deleteConversation(conversationId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/conversations/{conversationId}/ask")
    public ResponseEntity<ReportAnswerResponseDto> askConversation(
            @PathVariable Long conversationId,
            @RequestParam String query,
            @RequestParam(defaultValue = "5") int topK
    ) {
        var conversationHistory = chatSessionService.getRecentExchanges(conversationId, 6);
        chatSessionService.appendUserMessage(conversationId, query, topK);
        ReportAnswerResponseDto response = reportQaService.askReport(query, topK, conversationHistory);
        chatSessionService.appendAssistantMessage(conversationId, response, topK);
        chatSessionService.updateConversationTitleFromQuestion(conversationId, query);
        return ResponseEntity.ok(response);
    }

    @GetMapping(value = "/conversations/{conversationId}/ask/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<SearchAnswerStreamEventDto>> streamConversationAnswer(
            @PathVariable Long conversationId,
            @RequestParam String query,
            @RequestParam(defaultValue = "5") int topK
    ) {
        var conversationHistory = chatSessionService.getRecentExchanges(conversationId, 6);
        chatSessionService.appendUserMessage(conversationId, query, topK);

        return reportQaService.streamAskReport(query, topK, conversationHistory)
                .doOnNext(event -> {
                    if ("complete".equals(event.type()) && event.response() != null) {
                        chatSessionService.appendAssistantMessage(conversationId, event.response(), topK);
                        chatSessionService.updateConversationTitleFromQuestion(conversationId, query);
                    }
                })
                .map(event -> ServerSentEvent.<SearchAnswerStreamEventDto>builder()
                        .event(event.type())
                        .data(event)
                        .build());
    }
}
