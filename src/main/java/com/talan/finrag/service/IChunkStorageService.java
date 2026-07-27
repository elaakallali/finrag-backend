package com.talan.finrag.service;

import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.model.Chunk;

import java.util.List;
import java.util.Map;

public interface IChunkStorageService {

    List<Chunk> store(List<Chunk> chunks, String document, DocumentType documentType, Map<String, Object> metadata);

    void deleteByIngestionKey(DocumentType documentType, String ingestionKey);
}
