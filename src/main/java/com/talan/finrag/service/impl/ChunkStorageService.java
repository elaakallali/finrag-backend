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

import java.time.Instant;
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
    public List<Chunk> store(
            List<Chunk> chunks,
            String document,
            DocumentType documentType,
            String chunkConfig,
            UUID ingestionId,
            UUID conversationId
    ) {
        log.info("[VECTOR STORE] Preparation de {} chunks pour '{}' → table {}",
                chunks.size(), document, documentType.getValue());

        // Un meme fichier ne doit pas etre indexe plusieurs fois : on remplace les anciens chunks
        deleteByFilename(document, documentType);

        List<Document> documents = new ArrayList<>();
        int total = chunks.size();
        String uploadedAt = Instant.now().toString();

        for (Chunk chunk : chunks) {
            Map<String, Object> metadata = new HashMap<>();
            metadata.put("chunk", chunk.id());
            metadata.put("total", total);
            metadata.put("source", document);
            metadata.put("filename", document);
            metadata.put("documentType", documentType.getValue());
            metadata.put("chunkConfig", chunkConfig);
            metadata.put("uploadedAt", uploadedAt);
            if (ingestionId != null) {
                metadata.put("ingestionId", ingestionId.toString());
            }
            if (conversationId != null) {
                metadata.put("conversationId", conversationId.toString());
            }

            documents.add(new Document(chunk.content(), metadata));
        }

        log.info("[VECTOR STORE] Embedding + insertion en cours...");
        vectorStoreRouter.get(documentType).add(documents);

        log.info("[VECTOR STORE] {} chunks indexes dans {}", chunks.size(), documentType.getValue());
        return chunks;
    }

    @Override
    public int deleteByIngestionId(UUID ingestionId, DocumentType documentType) {
        String tableName = tableName(documentType);
        log.info("Suppression des chunks pour ingestionId={} dans {}", ingestionId, tableName);
        return jdbcTemplate.update(
                "DELETE FROM " + tableName + " WHERE metadata->>'ingestionId' = ?",
                ingestionId.toString()
        );
    }

    @Override
    public int deleteByFilename(String filename, DocumentType documentType) {
        String tableName = tableName(documentType);
        log.info("Suppression des anciens chunks de '{}' dans {}", filename, tableName);
        return jdbcTemplate.update(
                "DELETE FROM " + tableName + " WHERE metadata->>'filename' = ? OR metadata->>'source' = ?",
                filename,
                filename
        );
    }

    @Override
    public void clearTable(DocumentType documentType) {
        String tableName = tableName(documentType);
        log.info("Vidage de la table {}", tableName);
        jdbcTemplate.execute("TRUNCATE TABLE " + tableName);
    }

    private String tableName(DocumentType documentType) {
        return documentType == DocumentType.REPORT
                ? vectorStoreProperties.reportTable()
                : vectorStoreProperties.regulationTable();
    }
}
