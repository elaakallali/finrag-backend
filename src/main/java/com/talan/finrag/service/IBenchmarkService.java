package com.talan.finrag.service;

import com.talan.finrag.dto.BenchmarkResponseDto;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface IBenchmarkService {

    BenchmarkResponseDto benchmarkReport(
            MultipartFile reportFile,
            MultipartFile questionsFile,
            List<String> strategies,
            List<Integer> chunkSizesTokens,
            List<Double> overlapRatios,
            int topK,
            String mode
    ) throws Exception;
}
