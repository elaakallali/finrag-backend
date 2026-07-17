package com.talan.finrag.service;

import com.talan.finrag.dto.SearchResultDto;

import java.util.List;

public interface IMultiStoreSearchService {

    List<SearchResultDto> searchAll(String query, int topK);
}
