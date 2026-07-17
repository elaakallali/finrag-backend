package com.talan.finrag.controller;

import com.talan.finrag.dto.RagQueryResponseDto;
import com.talan.finrag.service.IRagQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/rag")
@RequiredArgsConstructor
public class RagQueryController {

    private final IRagQueryService ragQueryService;

    @PostMapping("/ask")
    public ResponseEntity<RagQueryResponseDto> ask(@RequestParam String question) {
        return ResponseEntity.ok(ragQueryService.ask(question));
    }
}
