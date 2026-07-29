package com.talan.finrag.dto;

import java.time.Instant;
import java.util.UUID;

public record ConversationDto(
        UUID id,
        String documentName,
        Instant createdAt
) {}
