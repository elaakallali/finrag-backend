package com.talan.finrag.service;

import com.talan.finrag.dto.SearchResultDto;
import com.talan.finrag.enums.DocumentType;

import java.util.List;

public interface IKeywordSearchService {

    /**
     * Recherche plein texte (PostgreSQL tsvector/tsquery) en complément de la recherche
     * vectorielle : rattrape les chunks contenant littéralement les termes de la question mais
     * mal classés par similarité cosinus (score d'embedding trop plat entre chunks du même
     * domaine financier).
     */
    List<SearchResultDto> search(String query, int limit, DocumentType documentType);
}
