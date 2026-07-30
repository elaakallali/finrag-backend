package com.talan.finrag.service;

import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.model.Chunk;
import org.springframework.ai.vectorstore.VectorStore;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface IChunkStorageService {

    /**
     * conversationId est null pour les règlements (jamais scindés par conversation), et renseigné
     * pour les rapports (permet de filtrer la recherche plus tard sur cette conversation précise).
     */
    List<Chunk> store(List<Chunk> chunks, List<Integer> pages, String document, DocumentType documentType, UUID conversationId);

    List<Chunk> store(List<Chunk> chunks, VectorStore targetStore, String document, Map<String, Object> extraMetadata);

    int deleteByDocument(String document, DocumentType documentType);
}