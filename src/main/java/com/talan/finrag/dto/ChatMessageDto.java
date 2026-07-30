package com.talan.finrag.dto;

import java.time.LocalDateTime;
import java.util.List;

public record ChatMessageDto(
        Long id,
        Long conversationId,
        String role,
        String content,
        List<ReportAnswerSourceDto> sources,
        Integer topK,
        LocalDateTime createdAt
) {
}
