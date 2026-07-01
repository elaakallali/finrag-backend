package com.talan.finrag.service;

import com.talan.finrag.dto.DocumentUploadResponseDto;
import org.springframework.web.multipart.MultipartFile;

public interface IDocumentService {

    DocumentUploadResponseDto ingestReport(MultipartFile file, String strategy, Integer maxTokens, Integer overlapTokens, String benchmarkRunId) throws Exception;

    DocumentUploadResponseDto ingestRegulation(MultipartFile file, String strategy, Integer maxTokens, Integer overlapTokens, String benchmarkRunId) throws Exception;

    DocumentUploadResponseDto ingestReportDynamic(MultipartFile file, String chunkingStrategy, Integer maxTokens, Integer overlapTokens, String benchmarkRunId) throws Exception;

    DocumentUploadResponseDto ingestRegulationDynamic(MultipartFile file, String chunkingStrategy, Integer maxTokens, Integer overlapTokens, String benchmarkRunId) throws Exception;
}
