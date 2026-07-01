package com.talan.finrag.service.impl;

import com.talan.finrag.dto.IngestionHistoryDto;
import com.talan.finrag.enums.DocumentType;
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
                       boolean dynamicMode) {
        ingestionHistoryRepository.save(
                documentName,
                documentType,
                chunkCount,
                strategy,
                maxTokens,
                overlapTokens,
                dynamicMode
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
                        history.createdAt()
                ))
                .toList();
    }
}
