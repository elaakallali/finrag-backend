package com.talan.finrag.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ConversationSummaryDto(
        UUID conversationId,
        Instant createdAt,
        List<String> documents,
        String preview
) {}
