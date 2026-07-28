package com.talan.finrag.dto;

import com.talan.finrag.enums.IngestionStatus;

import java.util.UUID;

/** Statut d'une ingestion en cours (pousse via WebSocket /topic/ingestion/{id}). */
public record IngestionProgressDto(
        UUID id,
        IngestionStatus status,
        String currentStep,
        String errorMessage
) {}
