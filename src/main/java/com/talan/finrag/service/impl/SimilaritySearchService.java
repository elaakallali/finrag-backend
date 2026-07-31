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
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class SimilaritySearchService implements ISimilaritySearchService {

    private final VectorStoreRouter vectorStoreRouter;

    @Override
    public List<SearchResultDto> search(String query, int topK, DocumentType documentType, String benchmarkRunId) {
        return search(query, topK, documentType, benchmarkRunId, Map.of());
    }

    public List<SearchResultDto> search(
            String query,
            int topK,
            DocumentType documentType,
            String benchmarkRunId,
            Map<String, String> metadataFilters
    ) {
        log.info("Recherche dans {} : '{}' (topK={})", documentType.getValue(), query, topK);

        SearchRequest.Builder requestBuilder = SearchRequest.builder()
                .query(query)
                .topK(topK);

        String filterExpression = buildFilterExpression(benchmarkRunId, metadataFilters);
        if (filterExpression != null) {
            requestBuilder.filterExpression(filterExpression);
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

    private String buildFilterExpression(String benchmarkRunId, Map<String, String> metadataFilters) {
        List<String> conditions = new java.util.ArrayList<>();

        if (benchmarkRunId != null && !benchmarkRunId.isBlank()) {
            conditions.add("benchmarkRunId == '" + escapeFilterValue(benchmarkRunId) + "'");
        }

        if (metadataFilters != null && !metadataFilters.isEmpty()) {
            String metadataCondition = metadataFilters.entrySet().stream()
                    .filter(entry -> entry.getKey() != null && !entry.getKey().isBlank())
                    .filter(entry -> entry.getValue() != null && !entry.getValue().isBlank())
                    .map(entry -> entry.getKey() + " == '" + escapeFilterValue(entry.getValue()) + "'")
                    .collect(Collectors.joining(" && "));

            if (!metadataCondition.isBlank()) {
                conditions.add(metadataCondition);
            }
        }

        if (conditions.isEmpty()) {
            return null;
        }

        return String.join(" && ", conditions);
    }

    private String escapeFilterValue(String value) {
        return value.replace("'", "\\'");
    }
}
