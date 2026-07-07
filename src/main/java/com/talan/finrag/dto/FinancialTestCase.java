package com.talan.finrag.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record FinancialTestCase(
        int id,
        String category,
        String question,
        @JsonProperty("expected_answer") String expectedAnswer,
        @JsonProperty("source_pages") String sourcePages,
        String difficulty,
        @JsonProperty("expected_behavior") String expectedBehavior
) {}
