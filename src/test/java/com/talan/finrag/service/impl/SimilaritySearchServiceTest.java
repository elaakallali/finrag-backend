package com.talan.finrag.service.impl;

import com.talan.finrag.dto.SearchResultDto;
import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.service.IKeywordSearchService;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SimilaritySearchServiceTest {

    @Mock
    private VectorStoreRouter vectorStoreRouter;

    @Mock
    private VectorStore reportVectorStore;

    @Mock
    private VectorStore regulationVectorStore;

    @Mock
    private IKeywordSearchService keywordSearchService;

    private SimilaritySearchService similaritySearchService;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        similaritySearchService = new SimilaritySearchService(vectorStoreRouter, keywordSearchService);
        when(vectorStoreRouter.get(DocumentType.REPORT)).thenReturn(reportVectorStore);
        when(vectorStoreRouter.get(DocumentType.REGULATION)).thenReturn(regulationVectorStore);
        when(keywordSearchService.search(any(), anyInt(), any())).thenReturn(List.of());
    }

    @Test
    void searchAll_mergesResultsFromBothStoresSortedByScoreDescending() {
        Document reportLow = documentWithScore("report-low", 0.40);
        Document reportHigh = documentWithScore("report-high", 0.90);
        Document regulationMid = documentWithScore("regulation-mid", 0.70);

        when(reportVectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(reportLow, reportHigh));
        when(regulationVectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(regulationMid));

        var results = similaritySearchService.searchAll("résultat net 2025", 5);

        assertThat(results).extracting(r -> r.content())
                .containsExactly("report-high", "regulation-mid", "report-low");
        assertThat(results).extracting(r -> r.documentType())
                .containsExactly(DocumentType.REPORT, DocumentType.REGULATION, DocumentType.REPORT);
    }

    @Test
    void searchAll_keepsFullReportQuotaAndCapsRegulationToSupplementQuota() {
        // fin_regulation peut scorer artificiellement haut sur des questions chiffrées sans jamais
        // y répondre ; il ne doit donc pas pouvoir évincer les résultats de fin_report du contexte.
        Document a = documentWithScore("a", 0.95);
        Document b = documentWithScore("b", 0.90);
        Document c = documentWithScore("c", 0.85);
        Document regulationNoise = documentWithScore("regulation-noise", 0.99);

        when(reportVectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(a, b, c));
        when(regulationVectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(regulationNoise));

        var results = similaritySearchService.searchAll("question", 3);

        assertThat(results).extracting(r -> r.content())
                .containsExactly("regulation-noise", "a", "b", "c");
        verify(regulationVectorStore).similaritySearch(Mockito.<SearchRequest>argThat(request -> request.getTopK() == 3));
    }

    @Test
    void searchAll_appendsKeywordMatchesNotAlreadyFoundByEmbeddingSearch() {
        // Avec un petit modèle d'embedding, un chunk contenant littéralement le terme cherché peut
        // se classer hors du topK vectoriel (vérifié empiriquement) ; la recherche par mots-clés
        // doit alors le rattraper, sans dupliquer un chunk déjà remonté par l'embedding.
        Document embeddingMatch = documentWithScore("embedding-match", 0.65);
        SearchResultDto keywordOnlyMatch = new SearchResultDto(
                "keyword-only-match", Map.of("filename", "f.pdf"), 0.09, DocumentType.REPORT);
        SearchResultDto duplicateOfEmbeddingMatch = new SearchResultDto(
                "embedding-match", Map.of("filename", "f.pdf"), 0.09, DocumentType.REPORT);

        when(reportVectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(embeddingMatch));
        when(regulationVectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());
        when(keywordSearchService.search(any(), anyInt(), any()))
                .thenReturn(List.of(duplicateOfEmbeddingMatch, keywordOnlyMatch));

        var results = similaritySearchService.searchAll("chiffre d'affaires", 5);

        assertThat(results).extracting(SearchResultDto::content)
                .containsExactly("embedding-match", "keyword-only-match");
    }

    private Document documentWithScore(String text, double score) {
        return Document.builder()
                .text(text)
                .metadata(Map.of("filename", text + ".pdf", "page", 1))
                .score(score)
                .build();
    }
}
