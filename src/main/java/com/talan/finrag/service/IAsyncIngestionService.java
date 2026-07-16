package com.talan.finrag.service;

import com.talan.finrag.dto.IngestionJobStartResponseDto;
import com.talan.finrag.dto.IngestionProgressResponseDto;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Optional;

public interface IAsyncIngestionService {

    IngestionJobStartResponseDto startReportIngestion(
            MultipartFile file,
            String strategy,
            Integer maxTokens,
            Integer overlapTokens
    ) throws IOException;

    IngestionJobStartResponseDto startReportDynamicIngestion(
            MultipartFile file,
            String chunkingStrategy,
            Integer maxTokens,
            Integer overlapTokens
    ) throws IOException;

    IngestionJobStartResponseDto startRegulationIngestion(
            MultipartFile file,
            String strategy,
            Integer maxTokens,
            Integer overlapTokens
    ) throws IOException;

    IngestionJobStartResponseDto startRegulationDynamicIngestion(
            MultipartFile file,
            String chunkingStrategy,
            Integer maxTokens,
            Integer overlapTokens
    ) throws IOException;

    Optional<IngestionProgressResponseDto> getProgress(String jobId);

    boolean cancelJob(String jobId);
}
