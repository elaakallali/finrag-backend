package com.talan.finrag.service;

import com.talan.finrag.dto.SearchResultDto;
import com.talan.finrag.enums.DocumentType;

import java.util.List;
import java.util.Map;

public interface ISimilaritySearchService {

    List<SearchResultDto> search(String query, int topK, DocumentType documentType, String benchmarkRunId);

    List<SearchResultDto> search(
            String query,
            int topK,
            DocumentType documentType,
            String benchmarkRunId,
            Map<String, String> metadataFilters
    );
}
