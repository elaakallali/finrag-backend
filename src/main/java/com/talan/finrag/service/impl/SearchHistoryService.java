package com.talan.finrag.service.impl;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.talan.finrag.dto.ReportAnswerResponseDto;
import com.talan.finrag.dto.ReportAnswerSourceDto;
import com.talan.finrag.dto.SearchHistoryItemDto;
import com.talan.finrag.model.SearchHistory;
import com.talan.finrag.repository.SearchHistoryRepository;
import com.talan.finrag.service.ISearchHistoryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class SearchHistoryService implements ISearchHistoryService {

    private static final TypeReference<List<ReportAnswerSourceDto>> SOURCES_TYPE = new TypeReference<>() {
    };

    private final SearchHistoryRepository searchHistoryRepository;
    private final ObjectMapper objectMapper;
    private final Sinks.Many<SearchHistoryItemDto> historySink = Sinks.many().multicast().directBestEffort();

    @Override
    public void save(String question, ReportAnswerResponseDto response, Integer topK) {
        try {
            SearchHistory savedHistory = searchHistoryRepository.saveAndReturn(
                    question,
                    response.answer(),
                    objectMapper.writeValueAsString(response.sources()),
                    topK
            );
            SearchHistoryItemDto historyItem = toDto(savedHistory);
            historySink.tryEmitNext(historyItem);
        }
        catch (Exception exception) {
            log.warn("Unable to persist search history for question '{}'", question, exception);
        }
    }

    @Override
    public List<SearchHistoryItemDto> getHistory() {
        return searchHistoryRepository.findAll().stream()
                .map(this::toDto)
                .toList();
    }

    @Override
    public List<SearchHistoryItemDto> getRecentHistory(int limit) {
        return searchHistoryRepository.findRecent(limit).stream()
                .map(this::toDto)
                .toList();
    }

    @Override
    public Flux<SearchHistoryItemDto> streamHistory() {
        return historySink.asFlux();
    }

    @Override
    public void deleteById(Long id) {
        searchHistoryRepository.deleteById(id);
    }

    @Override
    public void clear() {
        searchHistoryRepository.deleteAll();
    }

    private SearchHistoryItemDto toDto(SearchHistory history) {
        return new SearchHistoryItemDto(
                history.id(),
                history.question(),
                history.answer(),
                readSources(history.sourcesJson()),
                history.topK(),
                history.createdAt()
        );
    }

    private List<ReportAnswerSourceDto> readSources(String sourcesJson) {
        if (sourcesJson == null || sourcesJson.isBlank()) {
            return List.of();
        }

        try {
            return objectMapper.readValue(sourcesJson, SOURCES_TYPE);
        }
        catch (Exception exception) {
            log.warn("Unable to deserialize search history sources", exception);
            return List.of();
        }
    }
}
