package com.talan.finrag.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.talan.finrag.dto.MultiStoreSearchResult;
import com.talan.finrag.dto.SearchResultDto;
import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.service.IConversationService;
import com.talan.finrag.service.IPromptBuilderService;
import com.talan.finrag.service.ISimilaritySearchService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import reactor.core.publisher.Flux;
import reactor.test.StepVerifier;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReportQueryServiceTest {

    private static final UUID CONVERSATION_ID = UUID.randomUUID();

    @Mock
    private ISimilaritySearchService similaritySearchService;

    @Mock
    private IPromptBuilderService promptBuilderService;

    @Mock
    private IConversationService conversationService;

    @Mock
    private ChatModel chatModel;

    private ReportQueryService reportQueryService;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        reportQueryService = new ReportQueryService(
                similaritySearchService, promptBuilderService, conversationService, chatModel, new ObjectMapper());
        when(conversationService.getHistory(CONVERSATION_ID)).thenReturn(List.of());
    }

    @Test
    void ask_streamsTokensThenSources_whenChatModelSucceeds() {
        SearchResultDto result = new SearchResultDto(
                "Résultat net de l'exercice : 10 109 969 €",
                Map.of("filename", "fin-reports.pdf", "page", 2),
                0.91,
                DocumentType.REPORT
        );
        MultiStoreSearchResult searchResult = new MultiStoreSearchResult(List.of(result), List.of());
        Prompt prompt = new Prompt("prompt rendu");

        when(similaritySearchService.searchAll("Quel est le résultat net de l'exercice 2025 ?", 10, CONVERSATION_ID))
                .thenReturn(searchResult);
        when(promptBuilderService.buildPrompt(any(), any(), any(), any())).thenReturn(prompt);
        when(chatModel.stream(prompt)).thenReturn(Flux.just(
                chunk("Le résultat net "),
                chunk("est de 10 109 969 €.")
        ));

        StepVerifier.create(reportQueryService.ask("Quel est le résultat net de l'exercice 2025 ?", null, CONVERSATION_ID))
                .expectNextMatches(event -> "token".equals(event.event()) && "Le résultat net ".equals(event.data()))
                .expectNextMatches(event -> "token".equals(event.event()) && "est de 10 109 969 €.".equals(event.data()))
                .expectNextMatches(event -> "sources".equals(event.event()) && event.data().contains("fin-reports.pdf"))
                .verifyComplete();

        verify(conversationService).appendMessage(eq(CONVERSATION_ID), eq("user"), eq("Quel est le résultat net de l'exercice 2025 ?"));
        verify(conversationService).appendMessage(eq(CONVERSATION_ID), eq("assistant"), eq("Le résultat net est de 10 109 969 €."));
    }

    @Test
    void ask_fallsBackToExtractiveAnswer_whenChatModelStreamFails() {
        SearchResultDto result = new SearchResultDto(
                "Résultat net de l'exercice : 10 109 969 €",
                Map.of("filename", "fin-reports.pdf", "page", 2),
                0.91,
                DocumentType.REPORT
        );
        MultiStoreSearchResult searchResult = new MultiStoreSearchResult(List.of(result), List.of());
        Prompt prompt = new Prompt("prompt rendu");

        when(similaritySearchService.searchAll(any(), anyInt(), eq(CONVERSATION_ID))).thenReturn(searchResult);
        when(promptBuilderService.buildPrompt(any(), any(), any(), any())).thenReturn(prompt);
        when(chatModel.stream(prompt)).thenReturn(Flux.error(new RuntimeException("Ollama indisponible")));

        StepVerifier.create(reportQueryService.ask("question", null, CONVERSATION_ID))
                .expectNextMatches(event -> "token".equals(event.event()) && event.data().contains("10 109 969"))
                .expectNextMatches(event -> "sources".equals(event.event()))
                .verifyComplete();
    }

    @Test
    void ask_returnsNoResultsMessage_withoutCallingChatModel_whenNoSearchResults() {
        when(similaritySearchService.searchAll(any(), anyInt(), eq(CONVERSATION_ID)))
                .thenReturn(new MultiStoreSearchResult(List.of(), List.of()));

        StepVerifier.create(reportQueryService.ask("question sans résultat", null, CONVERSATION_ID))
                .expectNextMatches(event -> "token".equals(event.event()) && event.data().contains("Aucune information pertinente"))
                .expectNextMatches(event -> "sources".equals(event.event()))
                .verifyComplete();
    }

    private ChatResponse chunk(String text) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(text))));
    }
}
