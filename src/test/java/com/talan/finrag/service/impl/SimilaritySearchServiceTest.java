package com.talan.finrag.service.impl;

import com.talan.finrag.dto.MultiStoreSearchResult;
import com.talan.finrag.enums.DocumentType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.MockitoAnnotations;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SimilaritySearchServiceTest {

    @Mock
    private VectorStoreRouter vectorStoreRouter;

    @Mock
    private VectorStore reportVectorStore;

    @Mock
    private VectorStore regulationVectorStore;

    private SimilaritySearchService similaritySearchService;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        similaritySearchService = new SimilaritySearchService(vectorStoreRouter);
        when(vectorStoreRouter.get(DocumentType.REPORT)).thenReturn(reportVectorStore);
        when(vectorStoreRouter.get(DocumentType.REGULATION)).thenReturn(regulationVectorStore);
    }

    @Test
    void searchAll_keepsReportAndRegulationResultsInSeparateLists() {
        Document reportHigh = documentWithScore("report-high", 0.90);
        Document reportLow = documentWithScore("report-low", 0.40);
        Document regulationMatch = documentWithScore("regulation-match", 0.70);

        when(reportVectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(reportHigh, reportLow));
        when(regulationVectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(regulationMatch));

        MultiStoreSearchResult results = similaritySearchService.searchAll("résultat net 2025", 5, null);

        assertThat(results.reportResults()).extracting(r -> r.content())
                .containsExactly("report-high", "report-low");
        assertThat(results.regulationResults()).extracting(r -> r.content())
                .containsExactly("regulation-match");
        assertThat(results.allResults()).hasSize(3);
    }

    @Test
    void searchAll_usesRequestedTopKForReportButFixedQuotaForRegulation() {
        when(reportVectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());
        when(regulationVectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());

        similaritySearchService.searchAll("question", 8, null);

        verify(reportVectorStore).similaritySearch(Mockito.<SearchRequest>argThat(request -> request.getTopK() == 8));
        verify(regulationVectorStore).similaritySearch(Mockito.<SearchRequest>argThat(request -> request.getTopK() == 5));
    }

    @Test
    void searchAll_scopesReportSearchToConversation_butNeverRegulation() {
        UUID conversationId = UUID.randomUUID();
        when(reportVectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());
        when(regulationVectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());

        similaritySearchService.searchAll("question", 8, conversationId);

        verify(reportVectorStore).similaritySearch(Mockito.<SearchRequest>argThat(
                request -> request.getFilterExpression() != null));
        verify(regulationVectorStore).similaritySearch(Mockito.<SearchRequest>argThat(
                request -> request.getFilterExpression() == null));
    }

    private Document documentWithScore(String text, double score) {
        return Document.builder()
                .text(text)
                .metadata(Map.of("filename", text + ".pdf", "page", 1))
                .score(score)
                .build();
    }
}
