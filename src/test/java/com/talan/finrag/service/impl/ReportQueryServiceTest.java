package com.talan.finrag.service.impl;

import com.talan.finrag.dto.MultiStoreSearchResult;
import com.talan.finrag.dto.QueryResponseDto;
import com.talan.finrag.dto.SearchResultDto;
import com.talan.finrag.enums.DocumentType;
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

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;

class ReportQueryServiceTest {

    @Mock
    private ISimilaritySearchService similaritySearchService;

    @Mock
    private IPromptBuilderService promptBuilderService;

    @Mock
    private ChatModel chatModel;

    private ReportQueryService reportQueryService;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        reportQueryService = new ReportQueryService(similaritySearchService, promptBuilderService, chatModel);
    }

    @Test
    void ask_returnsLlmGeneratedAnswer_whenChatModelSucceeds() {
        SearchResultDto result = new SearchResultDto(
                "Résultat net de l'exercice : 10 109 969 €",
                Map.of("filename", "fin-reports.pdf", "page", 2),
                0.91,
                DocumentType.REPORT
        );
        MultiStoreSearchResult searchResult = new MultiStoreSearchResult(List.of(result), List.of());
        Prompt prompt = new Prompt("prompt rendu");

        when(similaritySearchService.searchAll("Quel est le résultat net de l'exercice 2025 ?", 10))
                .thenReturn(searchResult);
        when(promptBuilderService.buildPrompt(any(), any(), any())).thenReturn(prompt);
        when(chatModel.call(prompt)).thenReturn(new ChatResponse(
                List.of(new Generation(new AssistantMessage("Le résultat net de l'exercice 2025 est de 10 109 969 €.")))
        ));

        QueryResponseDto response = reportQueryService.ask("Quel est le résultat net de l'exercice 2025 ?", null);

        assertThat(response.answer()).isEqualTo("Le résultat net de l'exercice 2025 est de 10 109 969 €.");
        assertThat(response.sources()).hasSize(1);
        assertThat(response.sources().get(0).fileName()).isEqualTo("fin-reports.pdf");
    }

    @Test
    void ask_fallsBackToExtractiveAnswer_whenChatModelFails() {
        SearchResultDto result = new SearchResultDto(
                "Résultat net de l'exercice : 10 109 969 €",
                Map.of("filename", "fin-reports.pdf", "page", 2),
                0.91,
                DocumentType.REPORT
        );
        MultiStoreSearchResult searchResult = new MultiStoreSearchResult(List.of(result), List.of());
        Prompt prompt = new Prompt("prompt rendu");

        when(similaritySearchService.searchAll(any(), anyInt())).thenReturn(searchResult);
        when(promptBuilderService.buildPrompt(any(), any(), any())).thenReturn(prompt);
        when(chatModel.call(prompt)).thenThrow(new RuntimeException("Ollama indisponible"));

        QueryResponseDto response = reportQueryService.ask("question", null);

        assertThat(response.answer()).contains("10 109 969");
    }

    @Test
    void ask_returnsNoResultsMessage_withoutCallingChatModel_whenNoSearchResults() {
        when(similaritySearchService.searchAll(any(), anyInt())).thenReturn(new MultiStoreSearchResult(List.of(), List.of()));

        QueryResponseDto response = reportQueryService.ask("question sans résultat", null);

        assertThat(response.answer()).contains("Aucune information pertinente");
        assertThat(response.sources()).isEmpty();
    }
}
