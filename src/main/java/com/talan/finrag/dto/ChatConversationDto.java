package com.talan.finrag.dto;

import java.time.LocalDateTime;

public record ChatConversationDto(
        Long id,
        String title,
        String lastMessagePreview,
        String reportIngestionKey,
        String reportDocumentName,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
