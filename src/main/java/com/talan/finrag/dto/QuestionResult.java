package com.talan.finrag.dto;

public record QuestionResult(
        int questionId,
        String category,
        boolean hit,
        int rank,
        double topScore
) {}
