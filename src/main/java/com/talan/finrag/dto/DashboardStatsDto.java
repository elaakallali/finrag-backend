package com.talan.finrag.dto;

import java.util.List;

public record DashboardStatsDto(
        String lastUpdated,
        String period,
        long totalDocuments,
        long reportsCount,
        long regulationsCount,
        long totalChunks,
        long embeddingsCount,
        Double totalDocumentsTrendPct,
        Double reportsTrendPct,
        Double regulationsTrendPct,
        Double chunksTrendPct,
        boolean embeddingsSynced,
        LastIngestionDto lastIngestion,
        List<MonthlyUploadDto> uploadsByMonth,
        List<ActivityItemDto> recentActivity
) {
    public record LastIngestionDto(
            String filename,
            String uploadedAt,
            String status
    ) {}

    public record MonthlyUploadDto(
            String label,
            int year,
            long reports,
            long regulations
    ) {}

    public record ActivityItemDto(
            String id,
            String title,
            String status,
            String currentStep,
            String uploadedAt,
            String tone
    ) {}
}
