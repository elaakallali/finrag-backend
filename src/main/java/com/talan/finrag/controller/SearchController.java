package com.talan.finrag.controller;

import com.talan.finrag.dto.MultiStoreSearchResultDto;
import com.talan.finrag.dto.PromptBuildResponseDto;
import com.talan.finrag.dto.ReportAnswerResponseDto;
import com.talan.finrag.dto.SearchResultDto;
import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.service.IMultiStoreSearchService;
import com.talan.finrag.service.IPromptBuilderService;
import com.talan.finrag.service.IReportQaService;
import com.talan.finrag.service.ISimilaritySearchService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class SearchController {

    private final ISimilaritySearchService similaritySearchService;
    private final IReportQaService reportQaService;
    private final IMultiStoreSearchService multiStoreSearchService;
    private final IPromptBuilderService promptBuilderService;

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
