package com.talan.finrag.service;

import com.talan.finrag.dto.MultiStoreSearchResult;
import com.talan.finrag.dto.SearchResultDto;
import com.talan.finrag.enums.DocumentType;

import java.util.List;

public interface ISimilaritySearchService {

    List<SearchResultDto> search(String query, int topK, DocumentType documentType);

    /**
     * Recherche simultanément dans fin-report et fin-regulation, mais garde les deux résultats
     * dans des listes séparées (pas de fusion/tri commun) : chaque store a son propre topK et ne
     * fait plus concurrence à l'autre pour son classement.
     */
    MultiStoreSearchResult searchAll(String query, int topK);
}