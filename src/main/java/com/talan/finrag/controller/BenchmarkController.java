package com.talan.finrag.controller;

import com.talan.finrag.dto.BenchmarkRunResponseDto;
import com.talan.finrag.service.IBenchmarkService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class BenchmarkController {

    private final IBenchmarkService benchmarkService;

    @PostMapping(value = "/benchmark/run", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<BenchmarkRunResponseDto> runBenchmark(
            @RequestParam("file") MultipartFile file,
            @RequestParam("questionsFile") MultipartFile questionsFile
    ) throws Exception {
        return ResponseEntity.ok(benchmarkService.run(file, questionsFile));
    }
}
