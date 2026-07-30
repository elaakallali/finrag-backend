package com.talan.finrag.service.impl;

import com.talan.finrag.dto.SearchResultDto;
import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.service.IMultiStoreSearchService;
import com.talan.finrag.service.ISimilaritySearchService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class MultiStoreSearchService implements IMultiStoreSearchService {

    private final ISimilaritySearchService similaritySearchService;

    @Override
    public List<SearchResultDto> searchAll(String query, int topK) {
        log.info("Recherche multi-store (all) : '{}' (topK={})", query, topK);

        List<SearchResultDto> merged = new ArrayList<>();
        // null = pas de filtre conversation
        merged.addAll(similaritySearchService.search(query, topK, DocumentType.REPORT, null, null));
        merged.addAll(similaritySearchService.search(query, topK, DocumentType.REGULATION, null, null));

        return topResults(merged, topK);
    }

    @Override
    public List<SearchResultDto> searchForConversation(String query, int topK, UUID conversationId) {
        log.info("Recherche multi-store (conversation={}) : '{}' (topK={})",
                conversationId, query, topK);

        List<SearchResultDto> merged = new ArrayList<>();

        // REPORTS : filtrés par conversation
        merged.addAll(similaritySearchService.search(
                query, topK, DocumentType.REPORT, null, conversationId
        ));

        // REGULATIONS : tout le store (pas de conversationId)
        merged.addAll(similaritySearchService.search(
                query, topK, DocumentType.REGULATION, null, null
        ));

        return topResults(merged, topK);
    }

    private List<SearchResultDto> topResults(List<SearchResultDto> merged, int topK) {
        return merged.stream()
                .sorted(Comparator.comparing(
                        SearchResultDto::score,
                        Comparator.nullsLast(Comparator.reverseOrder())
                ))
                .limit(topK)
                .toList();
    }
}