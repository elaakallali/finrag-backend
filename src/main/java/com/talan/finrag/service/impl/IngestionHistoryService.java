package com.talan.finrag.service.impl;

import com.talan.finrag.dto.IngestionHistoryDto;
import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.model.IngestionHistory;
import com.talan.finrag.repository.IngestionHistoryRepository;
import com.talan.finrag.service.IIngestionHistoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class IngestionHistoryService implements IIngestionHistoryService {

    private final IngestionHistoryRepository ingestionHistoryRepository;

    @Override
    public void record(String documentName,
                       DocumentType documentType,
                       int chunkCount,
                       String strategy,
                       Integer maxTokens,
                       Integer overlapTokens,
                       boolean dynamicMode,
                       String ingestionKey,
                       String storedFilePath,
                       String storedContentType) {
        ingestionHistoryRepository.save(
                documentName,
                documentType,
                chunkCount,
                strategy,
                maxTokens,
                overlapTokens,
                dynamicMode,
                ingestionKey,
                storedFilePath,
                storedContentType
        );
    }

    @Override
    public List<IngestionHistoryDto> getHistory(DocumentType documentType) {
        return ingestionHistoryRepository.findByDocumentType(documentType).stream()
                .map(history -> new IngestionHistoryDto(
                        history.id(),
                        history.documentName(),
                        history.documentType(),
                        history.chunkCount(),
                        history.strategy(),
                        history.maxTokens(),
                        history.overlapTokens(),
                        history.dynamicMode(),
                        history.storedFilePath() != null && !history.storedFilePath().isBlank(),
                        history.createdAt()
                ))
                .toList();
    }

    @Override
    public IngestionHistory getHistoryEntry(Long id, DocumentType documentType) {
        return ingestionHistoryRepository.findByIdAndDocumentType(id, documentType);
    }

    @Override
    public void deleteHistoryEntry(Long id, DocumentType documentType) {
        ingestionHistoryRepository.deleteByIdAndDocumentType(id, documentType);
    }
}
