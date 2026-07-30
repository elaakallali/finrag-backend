package com.talan.finrag.dto;

import java.time.LocalDateTime;

public record ChatConversationDto(
        Long id,
        String title,
        String lastMessagePreview,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
