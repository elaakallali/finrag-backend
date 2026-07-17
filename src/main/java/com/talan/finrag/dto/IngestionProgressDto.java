package com.talan.finrag.dto;

import com.talan.finrag.enums.IngestionStatus;

import java.util.UUID;

/** Statut d'une ingestion en cours (lu par le polling Angular). */
public record IngestionProgressDto(
        UUID id,
        IngestionStatus status,
        String currentStep,
        String errorMessage
) {}
