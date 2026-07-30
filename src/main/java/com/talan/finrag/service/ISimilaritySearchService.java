package com.talan.finrag.service;

import com.talan.finrag.dto.SearchResultDto;
import com.talan.finrag.enums.DocumentType;

import java.util.List;
import java.util.UUID;

public interface ISimilaritySearchService {

    /**
     * @param chunkConfig     filtre optionnel (benchmark)
     * @param conversationId  filtre optionnel (rapports d'une discussion) — null = pas de filtre
     */
    List<SearchResultDto> search(
            String query,
            int topK,
            DocumentType documentType,
            String chunkConfig,
            UUID conversationId
    );
}                                                                                                                                                                                                                                                                                                                                                                                   