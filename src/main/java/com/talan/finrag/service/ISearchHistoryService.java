package com.talan.finrag.service;

import com.talan.finrag.dto.ReportAnswerResponseDto;
import com.talan.finrag.dto.SearchHistoryItemDto;
import reactor.core.publisher.Flux;

import java.util.List;

public interface ISearchHistoryService {

    void save(String question, ReportAnswerResponseDto response, Integer topK);

    List<SearchHistoryItemDto> getHistory();

    List<SearchHistoryItemDto> getRecentHistory(int limit);

    Flux<SearchHistoryItemDto> streamHistory();

    void deleteById(Long id);

    void clear();
}
