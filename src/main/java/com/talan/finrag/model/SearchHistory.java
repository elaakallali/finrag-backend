package com.talan.finrag.model;

import java.time.LocalDateTime;

public record SearchHistory(
        Long id,
        String question,
        String answer,
        String sourcesJson,
        Integer topK,
        LocalDateTime createdAt
) {
}
