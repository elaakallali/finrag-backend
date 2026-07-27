package com.talan.finrag.dto;

public record BenchmarkQuestionResultDto(
        int questionId,
        String category,
        boolean hit,
        Integer rank,
        Double topScore
) {
}
