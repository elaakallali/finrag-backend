package com.talan.finrag.service;

import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.model.Chunk;

import java.util.List;
import java.util.UUID;

public interface IChunkStorageService {

    List<Chunk> store(
            List<Chunk> chunks,
            String document,
            DocumentType documentType,
            String chunkConfig,
            UUID ingestionId,
            UUID conversationId
    );

    int deleteByIngestionId(UUID ingestionId, DocumentType documentType);

    int deleteByFilename(String filename, DocumentType documentType);

    void clearTable(DocumentType documentType);
}
