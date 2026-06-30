package com.talan.finrag.service.impl;

import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.model.Chunk;
import com.talan.finrag.service.IChunkStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class ChunkStorageService implements IChunkStorageService {

    private final VectorStoreRouter vectorStoreRouter;

    @Override
    public List<Chunk> store(List<Chunk> chunks, String document, DocumentType documentType) {
        log.info("Stockage de {} chunks pour {} dans {}", chunks.size(), document, documentType.getValue());
        store(chunks, vectorStoreRouter.get(documentType), document, Map.of("documentType", documentType.getValue()));
        log.info("{} chunks stockés dans {}", chunks.size(), documentType.getValue());
        return chunks;
    }

    @Override
    public List<Chunk> store(List<Chunk> chunks, VectorStore targetStore, String document, Map<String, Object> extraMetadata) {
        List<Document> documents = toDocuments(chunks, document, extraMetadata);
        targetStore.add(documents);
        return chunks;
    }

    private List<Document> toDocuments(List<Chunk> chunks, String document, Map<String, Object> extraMetadata) {
        List<Document> documents = new ArrayList<>();
        int total = chunks.size();

        for (Chunk chunk : chunks) {
            Map<String, Object> metadata = new HashMap<>(extraMetadata);
            metadata.put("chunk", chunk.id());
            metadata.put("total", total);
            metadata.put("source", document);
            metadata.put("filename", document);

            documents.add(new Document(chunk.content(), metadata));
        }

        return documents;
    }
}
