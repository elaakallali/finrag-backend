package com.talan.finrag.dto;

import java.util.List;
import java.util.Map;

public record BenchmarkRunResultDto(
        String benchmarkRunId,
        String mode,
        String strategy,
        Integer chunkSizeTokens,
        Double overlapRatio,
        Integer overlapTokens,
        Integer chunkCount,
        long chunkingDurationMs,
        long indexingDurationMs,
        int scoredQuestionsCount,
        int hits,
        double hitRate,
        Double averageTopScore,
        Map<String, Double> hitRateByCategory,
        List<BenchmarkQuestionResultDto> questionResults
) {
}
