package com.talan.finrag.dto;

import java.util.List;
import java.util.UUID;

public record ConversationHistoryDto(
        UUID conversationId,
        List<String> documents,
        List<ChatMessageDto> messages
) {}