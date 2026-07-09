package com.talan.finrag.model;

import java.util.Locale;

public record BenchmarkTestCase(
        int id,
        String category,
        String question,
        String expectedAnswer,
        String sourcePages,
        String vectorIndex,
        String difficulty,
        String expectedBehavior
) {
    public boolean isScorableForReports() {
        return vectorIndex != null
                && vectorIndex.toLowerCase(Locale.ROOT).contains("fin-report")
                && !"Hors contexte".equalsIgnoreCase(category);
    }
}
