package com.talan.finrag.model;

import java.time.LocalDateTime;

public record ChatMessage(
        Long id,
        Long conversationId,
        String role,
        String content,
        String sourcesJson,
        Integer topK,
        LocalDateTime createdAt
) {
}
