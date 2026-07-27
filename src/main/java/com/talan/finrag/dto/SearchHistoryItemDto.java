package com.talan.finrag.dto;

import java.time.LocalDateTime;
import java.util.List;

public record SearchHistoryItemDto(
        Long id,
        String question,
        String answer,
        List<ReportAnswerSourceDto> sources,
        Integer topK,
        LocalDateTime createdAt
) {
}
