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
import java.util.ArrayList;
import java.util.UUID;
@Slf4j
@Service
@RequiredArgsConstructor
public class SimilaritySearchService implements ISimilaritySearchService {

    private final VectorStoreRouter vectorStoreRouter;

    @Override
    public List<SearchResultDto> search(String query, int topK, DocumentType documentType, String chunkConfig,            UUID conversationId
) {
        log.info("Recherche dans {} : '{}' (topK={}, chunkConfig={}, conversationId={})",
                documentType.getValue(), query, topK, chunkConfig, conversationId);

        SearchRequest.Builder requestBuilder = SearchRequest.builder()
                .query(query)
                .topK(topK);

        List<String> filters = new ArrayList<>();
        if (chunkConfig != null && !chunkConfig.isBlank()) {
            filters.add("chunkConfig == '" + escape(chunkConfig) + "'");
        }
        if (conversationId != null) {
            filters.add("conversationId == '" + conversationId + "'");
        }
        if (!filters.isEmpty()) {
            requestBuilder.filterExpression(String.join(" && ", filters));
        }        

        SearchRequest request = requestBuilder.build();

        List<Document> results = vectorStoreRouter.get(documentType).similaritySearch(request);

        return results.stream()
                .map(document -> new SearchResultDto(
                        document.getText(),
                        document.getMetadata(),
                        document.getScore(),
                        documentType.getValue()
                ))
                .toList();
    }
        private String escape(String value) {
        return value.replace("'", "\\'");
    }
}
