package com.talan.finrag.controller;

import com.talan.finrag.dto.BenchmarkReport;
import com.talan.finrag.dto.BenchmarkRunRequest;
import com.talan.finrag.service.IBenchmarkService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/benchmark")
@RequiredArgsConstructor
public class BenchmarkController {

    private final IBenchmarkService benchmarkService;

    @PostMapping("/run")
    public ResponseEntity<BenchmarkReport> run(
            @RequestParam("file") MultipartFile file,
            @RequestParam("questionsFile") MultipartFile questionsFile,
            @RequestParam(required = false) List<String> strategies,
            @RequestParam(required = false) List<Integer> chunkSizesTokens,
            @RequestParam(required = false) Double overlapRatio,
            @RequestParam(required = false) Integer topK
    ) throws Exception {
        BenchmarkRunRequest request = new BenchmarkRunRequest(strategies, chunkSizesTokens, overlapRatio, topK);
        return ResponseEntity.ok(benchmarkService.run(file, questionsFile, request));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<String> handleInvalidRequest(IllegalArgumentException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(e.getMessage());
    }
}
