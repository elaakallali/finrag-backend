package com.talan.finrag.service;

import com.talan.finrag.dto.ReportAnswerResponseDto;
import com.talan.finrag.dto.SearchHistoryItemDto;

import java.util.List;

public interface ISearchHistoryService {

    void save(String question, ReportAnswerResponseDto response, Integer topK);

    List<SearchHistoryItemDto> getHistory();

    void deleteById(Long id);

    void clear();
}
