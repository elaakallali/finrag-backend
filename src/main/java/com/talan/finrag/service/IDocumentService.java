package com.talan.finrag.service;

import com.talan.finrag.dto.DocumentUploadResponseDto;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

public interface IDocumentService {

    DocumentUploadResponseDto ingestReport(
            MultipartFile file,
            String strategy,
            Integer chunkSize,
            Integer overlap,
            UUID ingestionId,
            UUID conversationId
    ) throws Exception;

    DocumentUploadResponseDto ingestRegulation(
            MultipartFile file,
            String strategy,
            Integer chunkSize,
            Integer overlap,
            UUID ingestionId,
            UUID conversationId
    ) throws Exception;
}
