package com.talan.finrag.service;

import com.talan.finrag.dto.MultiStoreSearchResult;
import com.talan.finrag.dto.SearchResultDto;
import com.talan.finrag.enums.DocumentType;

import java.util.List;
import java.util.UUID;

public interface ISimilaritySearchService {

    List<SearchResultDto> search(String query, int topK, DocumentType documentType, UUID conversationId);

    /**
     * conversationId scinde uniquement la recherche dans les rapports (fin_report) : les
     * règlements (fin_regulation) restent une base commune, toujours cherchée en entier.
     */
    MultiStoreSearchResult searchAll(String query, int topK, UUID conversationId);
}