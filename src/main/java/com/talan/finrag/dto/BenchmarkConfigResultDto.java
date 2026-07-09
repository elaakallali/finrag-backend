package com.talan.finrag.dto;

import java.util.List;
import java.util.Map;

public record BenchmarkConfigResultDto(
        String strategy,
        int chunkSizeTokens,
        double overlapRatio,
        String chunkConfig,
        int chunkCount,
        long chunkingDurationMs,
        long indexingDurationMs,
        int scoredQuestionsCount,
        int hits,
        double hitRate,
        Map<String, Double> hitRateByCategory,
        List<BenchmarkQuestionResultDto> questionResults
) {}
