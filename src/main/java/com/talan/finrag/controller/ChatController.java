package com.talan.finrag.controller;

import com.talan.finrag.dto.ChatConversationDto;
import com.talan.finrag.dto.ChatMessageDto;
import com.talan.finrag.dto.ReportAnswerResponseDto;
import com.talan.finrag.dto.SearchAnswerStreamEventDto;
import com.talan.finrag.service.IChatSessionService;
import com.talan.finrag.service.IDocumentService;
import com.talan.finrag.service.IReportQaService;
import com.talan.finrag.util.InMemoryMultipartFile;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.List;

@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
public class ChatController {

    private final IChatSessionService chatSessionService;
    private final IReportQaService reportQaService;
    private final IDocumentService documentService;

    private static final String CHAT_REPORT_STRATEGY = "table-aware";
    private static final int CHAT_REPORT_MAX_TOKENS = 800;
    private static final int CHAT_REPORT_OVERLAP_TOKENS = 100;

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

    @PostMapping(value = "/conversations/{conversationId}/report", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Mono<ResponseEntity<ChatConversationDto>> uploadConversationReport(
            @PathVariable Long conversationId,
            @RequestPart("file") FilePart file
    ) {
        return InMemoryMultipartFile.fromFilePart(file)
                .flatMap(multipartFile -> Mono.fromCallable(() -> {
                    var ingestionResult = documentService.ingestReportDynamic(
                            multipartFile,
                            CHAT_REPORT_STRATEGY,
                            CHAT_REPORT_MAX_TOKENS,
                            CHAT_REPORT_OVERLAP_TOKENS
                    );

                    return ResponseEntity.ok(chatSessionService.attachReport(
                            conversationId,
                            ingestionResult.ingestionKey(),
                            ingestionResult.document()
                    ));
                }))
                .subscribeOn(Schedulers.boundedElastic());
    }

    @GetMapping("/conversations/{conversationId}/ask")
    public ResponseEntity<ReportAnswerResponseDto> askConversation(
            @PathVariable Long conversationId,
            @RequestParam String query,
            @RequestParam(defaultValue = "5") int topK
    ) {
        ChatConversationDto conversation = chatSessionService.getConversation(conversationId);
        var conversationHistory = chatSessionService.getRecentExchanges(conversationId, 6);
        chatSessionService.appendUserMessage(conversationId, query, topK);
        ReportAnswerResponseDto response = reportQaService.askReport(
                query,
                topK,
                conversationHistory,
                conversation.reportIngestionKey()
        );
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
        ChatConversationDto conversation = chatSessionService.getConversation(conversationId);
        var conversationHistory = chatSessionService.getRecentExchanges(conversationId, 6);
        chatSessionService.appendUserMessage(conversationId, query, topK);

        return reportQaService.streamAskReport(query, topK, conversationHistory, conversation.reportIngestionKey())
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
