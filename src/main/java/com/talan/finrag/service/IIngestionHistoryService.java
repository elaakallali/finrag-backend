package com.talan.finrag.service;

import com.talan.finrag.dto.IngestionHistoryDto;
import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.model.IngestionHistory;

import java.util.List;

public interface IIngestionHistoryService {

    void record(String documentName,
                DocumentType documentType,
                int chunkCount,
                String strategy,
                Integer maxTokens,
                Integer overlapTokens,
                boolean dynamicMode,
                String ingestionKey,
                String storedFilePath,
                String storedContentType);

    List<IngestionHistoryDto> getHistory(DocumentType documentType);

    IngestionHistory getHistoryEntry(Long id, DocumentType documentType);

    void deleteHistoryEntry(Long id, DocumentType documentType);
}
