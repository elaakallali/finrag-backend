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
    public List<SearchResultDto> search(String query, int topK, DocumentType documentType, String chunkConfig) {
        log.info("Recherche dans {} : '{}' (topK={}, chunkConfig={})",
                documentType.getValue(), query, topK, chunkConfig);

        SearchRequest.Builder requestBuilder = SearchRequest.builder()
                .query(query)
                .topK(topK);

        if (chunkConfig != null && !chunkConfig.isBlank()) {
            requestBuilder.filterExpression("chunkConfig == '" + chunkConfig.replace("'", "\\'") + "'");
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
}
