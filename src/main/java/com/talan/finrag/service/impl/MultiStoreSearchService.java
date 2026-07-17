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

@Slf4j
@Service
@RequiredArgsConstructor
public class MultiStoreSearchService implements IMultiStoreSearchService {

    private final ISimilaritySearchService similaritySearchService;

    @Override
    public List<SearchResultDto> searchAll(String query, int topK) {
        log.info("Recherche multi-store : '{}' (topK={})", query, topK);

        // Fusionne les resultats des deux stores
        List<SearchResultDto> merged = new ArrayList<>();
        merged.addAll(similaritySearchService.search(query, topK, DocumentType.REPORT, null));
        merged.addAll(similaritySearchService.search(query, topK, DocumentType.REGULATION, null));

        // Trie par score (meilleur en premier) et garde les topK
        return merged.stream()
                .sorted(Comparator.comparing(
                        SearchResultDto::score,
                        Comparator.nullsLast(Comparator.reverseOrder())
                ))
                .limit(topK)
                .toList();
    }
}
