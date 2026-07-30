package com.talan.finrag.controller;

import com.talan.finrag.dto.MultiStoreSearchResultDto;
import com.talan.finrag.dto.PromptBuildResponseDto;
import com.talan.finrag.dto.ReportAnswerResponseDto;
import com.talan.finrag.dto.SearchAnswerStreamEventDto;
import com.talan.finrag.dto.SearchResultDto;
import com.talan.finrag.dto.SearchHistoryItemDto;
import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.service.IMultiStoreSearchService;
import com.talan.finrag.service.IPromptBuilderService;
import com.talan.finrag.service.IReportQaService;
import com.talan.finrag.service.ISearchHistoryService;
import com.talan.finrag.service.ISimilaritySearchService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class SearchController {

    private final ISimilaritySearchService similaritySearchService;
    private final IReportQaService reportQaService;
    private final IMultiStoreSearchService multiStoreSearchService;
    private final IPromptBuilderService promptBuilderService;
    private final ISearchHistoryService searchHistoryService;

    @PostMapping("/report/search")
    public ResponseEntity<List<SearchResultDto>> searchReport(
            @RequestParam String query,
            @RequestParam(defaultValue = "5") int topK,
            @RequestParam(required = false) String benchmarkRunId
    ) {
        return ResponseEntity.ok(similaritySearchService.search(query, topK, DocumentType.REPORT, benchmarkRunId));
    }

    @PostMapping("/report/ask")
    public ResponseEntity<ReportAnswerResponseDto> askReport(
            @RequestParam String query,
            @RequestParam(defaultValue = "5") int topK
    ) {
        return ResponseEntity.ok(reportQaService.askReport(query, topK));
    }

    @GetMapping("/report/ask")
    public ResponseEntity<ReportAnswerResponseDto> askReportGet(
            @RequestParam String query,
            @RequestParam(defaultValue = "5") int topK
    ) {
        return ResponseEntity.ok(reportQaService.askReport(query, topK));
    }

    @PostMapping("/search/ask")
    public ResponseEntity<ReportAnswerResponseDto> askAcrossStores(
            @RequestParam String query,
            @RequestParam(defaultValue = "5") int topK
    ) {
        ReportAnswerResponseDto response = reportQaService.askReport(
                query,
                topK,
                searchHistoryService.getRecentHistory(6)
        );
        searchHistoryService.save(query, response, topK);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/search/ask")
    public ResponseEntity<ReportAnswerResponseDto> askAcrossStoresGet(
            @RequestParam String query,
            @RequestParam(defaultValue = "5") int topK
    ) {
        ReportAnswerResponseDto response = reportQaService.askReport(
                query,
                topK,
                searchHistoryService.getRecentHistory(6)
        );
        searchHistoryService.save(query, response, topK);
        return ResponseEntity.ok(response);
    }

    @GetMapping(value = "/search/ask/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<SearchAnswerStreamEventDto>> askAcrossStoresStream(
            @RequestParam String query,
            @RequestParam(defaultValue = "5") int topK
    ) {
        AtomicBoolean saved = new AtomicBoolean(false);

        return reportQaService.streamAskReport(
                        query,
                        topK,
                        searchHistoryService.getRecentHistory(6)
                )
                .doOnNext(event -> {
                    if (!saved.get()
                            && "complete".equals(event.type())
                            && event.response() != null) {
                        searchHistoryService.save(query, event.response(), topK);
                        saved.set(true);
                    }
                })
                .map(event -> ServerSentEvent.<SearchAnswerStreamEventDto>builder()
                        .event(event.type())
                        .data(event)
                        .build());
    }

    @GetMapping("/search/history")
    public ResponseEntity<List<SearchHistoryItemDto>> getSearchHistory() {
        return ResponseEntity.ok(searchHistoryService.getHistory());
    }

    @GetMapping(value = "/search/history/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<SearchHistoryItemDto>> streamSearchHistory() {
        return searchHistoryService.streamHistory()
                .map(item -> ServerSentEvent.<SearchHistoryItemDto>builder()
                        .event("history_saved")
                        .data(item)
                        .build());
    }

    @DeleteMapping("/search/history/{id}")
    public ResponseEntity<Void> deleteSearchHistoryEntry(@PathVariable Long id) {
        searchHistoryService.deleteById(id);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/search/history")
    public ResponseEntity<Void> clearSearchHistory() {
        searchHistoryService.clear();
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/regulation/search")
    public ResponseEntity<List<SearchResultDto>> searchRegulation(
            @RequestParam String query,
            @RequestParam(defaultValue = "5") int topK,
            @RequestParam(required = false) String benchmarkRunId
    ) {
        return ResponseEntity.ok(similaritySearchService.search(query, topK, DocumentType.REGULATION, benchmarkRunId));
    }

    @PostMapping("/search/multi-store")
    public ResponseEntity<List<MultiStoreSearchResultDto>> searchMultiStore(
            @RequestParam String query,
            @RequestParam(defaultValue = "5") int topK
    ) {
        return ResponseEntity.ok(multiStoreSearchService.search(query, topK));
    }

    @GetMapping("/search/multi-store")
    public ResponseEntity<List<MultiStoreSearchResultDto>> searchMultiStoreGet(
            @RequestParam String query,
            @RequestParam(defaultValue = "5") int topK
    ) {
        return ResponseEntity.ok(multiStoreSearchService.search(query, topK));
    }

    @PostMapping("/prompt/build")
    public ResponseEntity<PromptBuildResponseDto> buildPrompt(
            @RequestParam String query,
            @RequestParam(defaultValue = "5") int topK
    ) {
        return ResponseEntity.ok(promptBuilderService.buildPrompt(query, topK));
    }

    @GetMapping("/prompt/build")
    public ResponseEntity<PromptBuildResponseDto> buildPromptGet(
            @RequestParam String query,
            @RequestParam(defaultValue = "5") int topK
    ) {
        return ResponseEntity.ok(promptBuilderService.buildPrompt(query, topK));
    }
}
