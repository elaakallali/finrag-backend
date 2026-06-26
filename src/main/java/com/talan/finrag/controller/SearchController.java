package com.talan.finrag.controller;

import com.talan.finrag.dto.SearchResultDto;
import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.service.ISimilaritySearchService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/documents")
@RequiredArgsConstructor
public class SearchController {

    private final ISimilaritySearchService similaritySearchService;

    @PostMapping("/fin-report/search")
    public List<SearchResultDto> searchReport(
            @RequestParam String query,
            @RequestParam(defaultValue = "5") int topK
    ) {
        return similaritySearchService.search(query, topK, DocumentType.REPORT);
    }

    @PostMapping("/fin-regulation/search")
    public List<SearchResultDto> searchRegulation(
            @RequestParam String query,
            @RequestParam(defaultValue = "5") int topK
    ) {
        return similaritySearchService.search(query, topK, DocumentType.REGULATION);
    }
}
