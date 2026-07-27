package com.talan.finrag.service;

import com.talan.finrag.dto.SearchResultDto;
import com.talan.finrag.enums.DocumentType;

import java.util.List;

public interface ISimilaritySearchService {

    List<SearchResultDto> search(String query, int topK, DocumentType documentType, String benchmarkRunId);
}
