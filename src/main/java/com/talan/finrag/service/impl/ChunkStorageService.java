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
import org.springframework.transaction.annotation.Transactional;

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
    @Transactional
    public List<Chunk> store(
            List<Chunk> chunks,
            String document,
            DocumentType documentType,
            String chunkConfig,
            UUID ingestionId,
            UUID conversationId
    ) {
        if (chunks == null || chunks.isEmpty()) {
            throw new IllegalArgumentException("Aucun chunk a indexer pour " + document);
        }

        log.info("[VECTOR STORE] Preparation de {} chunks pour '{}' → table {}",
                chunks.size(), document, documentType.getValue());

        // Remplace les anciens chunks du meme fichier dans ce store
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

        log.info("[VECTOR STORE] Embedding + insertion en cours ({} documents)...", documents.size());
        vectorStoreRouter.get(documentType).add(documents);

        // Verification : evite un faux statut INDEXED si rien n'a ete persisté
        if (ingestionId != null) {
            int persisted = countByIngestionId(ingestionId, documentType);
            if (persisted <= 0) {
                throw new IllegalStateException(
                        "Aucun chunk persisté dans " + tableName(documentType)
                                + " apres indexation (ingestionId=" + ingestionId + ")"
                );
            }
            log.info("[VECTOR STORE] Verification OK : {} chunks en base pour ingestionId={}",
                    persisted, ingestionId);
        } else {
            int persisted = countByFilename(document, documentType);
            if (persisted <= 0) {
                throw new IllegalStateException(
                        "Aucun chunk persisté dans " + tableName(documentType)
                                + " apres indexation (fichier=" + document + ")"
                );
            }
            log.info("[VECTOR STORE] Verification OK : {} chunks en base pour '{}'",
                    persisted, document);
        }

        return chunks;
    }

    @Override
    @Transactional
    public int deleteByIngestionId(UUID ingestionId, DocumentType documentType) {
        String tableName = tableName(documentType);
        log.info("Suppression des chunks pour ingestionId={} dans {}", ingestionId, tableName);
        return jdbcTemplate.update(
                "DELETE FROM " + tableName + " WHERE metadata->>'ingestionId' = ?",
                ingestionId.toString()
        );
    }

    @Override
    @Transactional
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
    @Transactional
    public void clearTable(DocumentType documentType) {
        String tableName = tableName(documentType);
        log.info("Vidage de la table {}", tableName);
        jdbcTemplate.execute("TRUNCATE TABLE " + tableName);
    }

    private int countByIngestionId(UUID ingestionId, DocumentType documentType) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM " + tableName(documentType) + " WHERE metadata->>'ingestionId' = ?",
                Integer.class,
                ingestionId.toString()
        );
        return count != null ? count : 0;
    }

    private int countByFilename(String filename, DocumentType documentType) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM " + tableName(documentType)
                        + " WHERE metadata->>'filename' = ? OR metadata->>'source' = ?",
                Integer.class,
                filename,
                filename
        );
        return count != null ? count : 0;
    }

    private String tableName(DocumentType documentType) {
        return documentType == DocumentType.REPORT
                ? vectorStoreProperties.reportTable()
                : vectorStoreProperties.regulationTable();
    }
}
