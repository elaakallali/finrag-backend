package com.talan.finrag.service.impl;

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

    private final VectorStoreRouter vectorStoreRouter;

    @Override
    public List<SearchResultDto> search(String query, int topK, DocumentType documentType, String benchmarkRunId) {
        log.info("Recherche dans {} : '{}' (topK={})", documentType.getValue(), query, topK);

        SearchRequest.Builder requestBuilder = SearchRequest.builder()
                .query(query)
                .topK(topK);

        if (benchmarkRunId != null && !benchmarkRunId.isBlank()) {
            requestBuilder.filterExpression("benchmarkRunId == '" + benchmarkRunId.replace("'", "\\'") + "'");
        }

        SearchRequest request = requestBuilder.build();

        List<Document> results = vectorStoreRouter.get(documentType).similaritySearch(request);

        return results.stream()
                .map(document -> new SearchResultDto(
                        document.getText(),
                        document.getMetadata(),
                        document.getScore()
                ))
                .toList();
    }
}
