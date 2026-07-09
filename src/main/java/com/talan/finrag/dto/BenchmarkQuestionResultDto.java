package com.talan.finrag.dto;

public record BenchmarkQuestionResultDto(
        int id,
        String category,
        String question,
        String expectedAnswer,
        boolean hit,
        Integer rank,
        Double topScore,
        String retrievedSnippet
) {}
