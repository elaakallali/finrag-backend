package com.talan.finrag.model;

import java.time.LocalDateTime;

public record ChatConversation(
        Long id,
        String title,
        String lastMessagePreview,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
