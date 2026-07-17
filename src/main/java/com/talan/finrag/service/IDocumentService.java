package com.talan.finrag.service;

import com.talan.finrag.dto.DocumentUploadResponseDto;
import com.talan.finrag.enums.IngestionStep;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;
import java.util.function.Consumer;

public interface IDocumentService {

    DocumentUploadResponseDto ingestReport(
            MultipartFile file, String strategy, Integer maxTokens, Double overlapRatio) throws Exception;

    DocumentUploadResponseDto ingestRegulationFromStoredFile(
            Path pdfPath, String documentName, String strategy, Consumer<IngestionStep> onStep) throws Exception;
}
