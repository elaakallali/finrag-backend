package com.talan.finrag.model;

import java.time.LocalDateTime;

public record ChatConversation(
        Long id,
        String title,
        String lastMessagePreview,
        String reportIngestionKey,
        String reportDocumentName,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
