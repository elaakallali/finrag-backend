package com.talan.finrag.service.impl;

import com.talan.finrag.config.VectorStoreProperties;
import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.model.Chunk;
import com.talan.finrag.service.IChunkStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ChunkStorageService implements IChunkStorageService {

    private final VectorStoreRouter vectorStoreRouter;
    private final JdbcTemplate jdbcTemplate;
    private final VectorStoreProperties vectorStoreProperties;

    @Override
    public List<Chunk> store(List<Chunk> chunks, List<Integer> pages, String document, DocumentType documentType, UUID conversationId) {
        log.info("Stockage de {} chunks pour {} dans {}", chunks.size(), document, documentType.getValue());

        List<Document> documents = new ArrayList<>();
        int total = chunks.size();

        for (int i = 0; i < chunks.size(); i++) {
            Chunk chunk = chunks.get(i);
            Integer page = pages != null && i < pages.size() ? pages.get(i) : null;

            Map<String, Object> metadata = new HashMap<>();
            metadata.put("chunk", chunk.id());
            metadata.put("total", total);
            metadata.put("source", document);
            metadata.put("filename", document);
            metadata.put("documentType", documentType.getValue());
            if (page != null) {
                metadata.put("page", page);
            }
            if (conversationId != null) {
                metadata.put("conversationId", conversationId.toSt&ring());
            }

            documents.add(new Document(chunk.content(), metadata));
        }

        vectorStoreRouter.get(documentType).add(documents);
        log.info("{} chunks stockés dans {}", chunks.size(), documentType.getValue());
        return chunks;
    }

    @Override
    public List<Chunk> store(List<Chunk> chunks, VectorStore targetStore, String document, Map<String, Object> extraMetadata) {
        List<Document> documents = toDocuments(chunks, document, extraMetadata);
        targetStore.add(documents);
        return chunks;
    }

    @Override
    public int deleteByDocument(String document, DocumentType documentType) {
        String table = documentType == DocumentType.REPORT
                ? vectorStoreProperties.reportTable()
                : vectorStoreProperties.regulationTable();
        String sql = "DELETE FROM " + vectorStoreProperties.schema() + "." + table + " WHERE metadata->>'source' = ?";
        int deleted = jdbcTemplate.update(sql, document);
        log.info("{} chunks supprimés pour {} dans {}", deleted, document, table);
        return deleted;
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