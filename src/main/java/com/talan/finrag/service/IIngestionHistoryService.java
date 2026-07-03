package com.talan.finrag.service;

import com.talan.finrag.dto.IngestionHistoryDto;
import com.talan.finrag.enums.DocumentType;

import java.util.List;

public interface IIngestionHistoryService {

    void record(String documentName,
                DocumentType documentType,
                int chunkCount,
                String strategy,
                Integer maxTokens,
                Integer overlapTokens,
                boolean dynamicMode);

    List<IngestionHistoryDto> getHistory(DocumentType documentType);
}
