package com.talan.finrag.service;

import com.talan.finrag.dto.SearchResultDto;
import com.talan.finrag.enums.DocumentType;

import java.util.List;

public interface ISimilaritySearchService {

    List<SearchResultDto> search(String query, int topK, DocumentType documentType);

    /**
     * Recherche simultanément dans tous les stores (fin-reports, fin-regulation),
     * fusionne les résultats et les trie par score décroissant, tronqués à topK au global.
     */
    List<SearchResultDto> searchAll(String query, int topK);
}
