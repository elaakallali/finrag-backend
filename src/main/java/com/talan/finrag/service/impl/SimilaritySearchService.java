package com.talan.finrag.service.impl;

import com.talan.finrag.dto.MultiStoreSearchResult;
import com.talan.finrag.dto.SearchResultDto;
import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.service.ISimilaritySearchService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.stereotype.Service;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class SimilaritySearchService implements ISimilaritySearchService {

    // fin_report et fin_regulation sont deux listes séparées (pas de fusion/tri commun) : chaque
    // store a son propre topK indépendant, ils ne se font pas concurrence pour le classement.
    private static final int REGULATION_TOP_K = 5;

    private final VectorStoreRouter vectorStoreRouter;

    @Override
    public List<SearchResultDto> search(String query, int topK, DocumentType documentType) {
        log.info("Recherche dans {} : '{}' (topK={})", documentType.getValue(), query, topK);

        SearchRequest request = SearchRequest.builder()
                .query(query)
                .topK(topK)
                .build();

        List<Document> results = vectorStoreRouter.get(documentType).similaritySearch(request);

        return results.stream()
                .map(document -> new SearchResultDto(
                        document.getText(),
                        document.getMetadata(),
                        document.getScore(),
                        documentType
                ))
                .toList();
    }

    @Override
    public MultiStoreSearchResult searchAll(String query, int topK) {
        List<SearchResultDto> reportResults = search(query, topK, DocumentType.REPORT);
        List<SearchResultDto> regulationResults = search(query, REGULATION_TOP_K, DocumentType.REGULATION);

        log.info(
                "Recherche multi-store : '{}' -> {} extraits de rapport, {} extraits réglementaires",
                query, reportResults.size(), regulationResults.size()
        );

        return new MultiStoreSearchResult(reportResults, regulationResults);
    }
}