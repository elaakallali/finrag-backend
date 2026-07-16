package com.talan.finrag.service.impl;

import com.talan.finrag.config.VectorStoreProperties;
import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.model.Chunk;
import com.talan.finrag.service.IChunkStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class ChunkStorageService implements IChunkStorageService {

    private final VectorStoreRouter vectorStoreRouter;
    private final JdbcTemplate jdbcTemplate;
    private final VectorStoreProperties vectorStoreProperties;

    @Override
    public List<Chunk> store(List<Chunk> chunks, String document, DocumentType documentType, Map<String, Object> metadata) {
        log.info("Stockage de {} chunks pour {} dans {}", chunks.size(), document, documentType.getValue());

        List<Document> documents = new ArrayList<>();
        int total = chunks.size();

        for (Chunk chunk : chunks) {
            Map<String, Object> chunkMetadata = new LinkedHashMap<>();
            chunkMetadata.put("chunk", chunk.id());
            chunkMetadata.put("total", total);
            chunkMetadata.put("source", document);
            chunkMetadata.put("filename", document);
            chunkMetadata.put("documentType", documentType.getValue());
            if (chunk.metadata() != null && !chunk.metadata().isEmpty()) {
                chunkMetadata.putAll(chunk.metadata());
            }
            if (metadata != null && !metadata.isEmpty()) {
                chunkMetadata.putAll(metadata);
            }

            documents.add(new Document(chunk.content(), chunkMetadata));
        }

        vectorStoreRouter.get(documentType).add(documents);

        log.info("{} chunks stockés dans {}", chunks.size(), documentType.getValue());
        return chunks;
    }

    @Override
    public void deleteByIngestionKey(DocumentType documentType, String ingestionKey) {
        if (ingestionKey == null || ingestionKey.isBlank()) {
            return;
        }

        String tableName = documentType == DocumentType.REPORT
                ? vectorStoreProperties.reportTable()
                : vectorStoreProperties.regulationTable();

        String sql = """
                DELETE FROM %s.%s
                WHERE metadata::jsonb ->> 'ingestionKey' = ?
                """.formatted(vectorStoreProperties.schema(), tableName);

        int deletedRows = jdbcTemplate.update(sql, ingestionKey);
        log.info("Deleted {} stored chunks from {} for ingestionKey={}",
                deletedRows,
                documentType.getValue(),
                ingestionKey);
    }
}
