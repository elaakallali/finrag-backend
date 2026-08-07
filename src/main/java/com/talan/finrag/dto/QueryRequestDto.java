package com.talan.finrag.dto;

import java.util.UUID;

public record QueryRequestDto(
        String question,
        Integer topK,
        UUID conversationId
) {}