package com.talan.finrag.service;

import com.talan.finrag.dto.MultiStoreSearchResultDto;

import java.util.List;

public interface IMultiStoreSearchService {

    List<MultiStoreSearchResultDto> search(String query, int topK);

    List<MultiStoreSearchResultDto> search(String query, int topK, String reportIngestionKey);
}
