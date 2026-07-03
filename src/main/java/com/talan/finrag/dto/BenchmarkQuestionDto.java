package com.talan.finrag.dto;

public record BenchmarkQuestionDto(
        int id,
        String category,
        String question,
        String expectedAnswer,
        String sourcePages
) {
}
