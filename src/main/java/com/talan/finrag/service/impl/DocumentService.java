package com.talan.finrag.service.impl;

import com.talan.finrag.dto.DocumentUploadResponseDto;
import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.model.Chunk;
import com.talan.finrag.service.IChunkStorageService;
import com.talan.finrag.service.IDocumentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentService implements IDocumentService {

    private final ParsingService parsingService;
    private final ChunkingStrategyFactory chunkingStrategyFactory;
    private final IChunkStorageService chunkStorageService;
    private final IngestionProgressService progressService;

    @Override
    public DocumentUploadResponseDto ingestReport(
            MultipartFile file,
            String strategy,
            Integer chunkSize,
            Integer overlap,
            UUID ingestionId,
            UUID conversationId
    ) throws Exception {
        return ingest(file, strategy, chunkSize, overlap, DocumentType.REPORT, ingestionId, conversationId);
    }

    @Override
    public DocumentUploadResponseDto ingestRegulation(
            MultipartFile file,
            String strategy,
            Integer chunkSize,
            Integer overlap,
            UUID ingestionId,
            UUID conversationId
    ) throws Exception {
        return ingest(file, strategy, chunkSize, overlap, DocumentType.REGULATION, ingestionId, conversationId);
    }

    private DocumentUploadResponseDto ingest(
            MultipartFile file,
            String strategy,
            Integer chunkSize,
            Integer overlap,
            DocumentType documentType,
            UUID ingestionId,
            UUID conversationId
    ) throws Exception {
        String document = resolveDocumentName(file);
        log.info("[INGESTION] Debut | fichier={} | store={} | strategy={} | conversationId={}",
                document, documentType.getValue(), strategy, conversationId);

        progressService.setStep(ingestionId, "parsing");
        log.info("[INGESTION] Etape 1/3 — Parsing du PDF en cours...");
        String markdown = parsingService.extractText(file);
        log.info("[INGESTION] Parsing termine ({} caracteres)", markdown.length());

        validateChunkConfig(chunkSize, overlap);
        progressService.setStep(ingestionId, "chunking");
        log.info("[INGESTION] Etape 2/3 — Chunking en cours (strategy={})...", strategy);
        List<String> sections = hasChunkConfig(chunkSize, overlap)
                ? chunkByTokenBudget(markdown, chunkSize, overlap)
                : chunkingStrategyFactory.getStrategy(strategy).chunkDocument(markdown);
        List<Chunk> chunks = buildChunks(sections);
        String chunkConfig = resolveChunkConfig(strategy, chunkSize, overlap);
        log.info("[INGESTION] Chunking termine ({} chunks, config={})", chunks.size(), chunkConfig);

        progressService.setStep(ingestionId, "storage");
        log.info("[INGESTION] Etape 3/3 — Embedding + stockage dans le vector store ({})...",
                documentType.getValue());
        List<Chunk> stored = chunkStorageService.store(
                chunks, document, documentType, chunkConfig, ingestionId, conversationId
        );

        log.info("[INGESTION] Termine avec succes | fichier={} | store={} | chunks={}",
                document, documentType.getValue(), stored.size());
        return new DocumentUploadResponseDto(
                "OK",
                document,
                stored.size(),
                stored
        );
    }

    private List<Chunk> buildChunks(List<String> sections) {
        List<Chunk> result = new ArrayList<>();

        for (int i = 0; i < sections.size(); i++) {
            String section = sections.get(i);
            String title = section
                    .split("\n")[0]
                    .replace("##", "")
                    .trim();

            result.add(new Chunk(i, title, section));
        }

        return result;
    }

    private List<String> chunkByTokenBudget(String markdown, int chunkSize, int overlap) {
        if (chunkSize <= 0) {
            throw new IllegalArgumentException("chunkSize doit etre superieur a 0");
        }
        if (overlap < 0 || overlap >= chunkSize) {
            throw new IllegalArgumentException("overlap doit etre positif et inferieur a chunkSize");
        }

        List<String> chunks = new ArrayList<>();
        String[] sections = markdown.replace("\r\n", "\n").replace('\r', '\n').split("(?=## )");

        for (String section : sections) {
            String trimmed = section.trim();
            if (trimmed.isBlank()) {
                continue;
            }
            chunks.addAll(splitSectionByTokens(trimmed, chunkSize, overlap));
        }

        return chunks;
    }

    private List<String> splitSectionByTokens(String section, int chunkSize, int overlap) {
        List<String> chunks = new ArrayList<>();
        List<String> tokens = Arrays.stream(section.split("\\s+"))
                .filter(token -> !token.isBlank())
                .toList();

        if (tokens.isEmpty()) {
            return chunks;
        }

        int start = 0;
        while (start < tokens.size()) {
            int end = Math.min(start + chunkSize, tokens.size());
            chunks.add(String.join(" ", tokens.subList(start, end)));

            if (end >= tokens.size()) {
                break;
            }
            int nextStart = end - overlap;
            start = nextStart <= start ? end : nextStart;
        }

        return chunks;
    }

    private boolean hasChunkConfig(Integer chunkSize, Integer overlap) {
        return chunkSize != null || overlap != null;
    }

    private void validateChunkConfig(Integer chunkSize, Integer overlap) {
        if (chunkSize == null || overlap == null) {
            if (hasChunkConfig(chunkSize, overlap)) {
                throw new IllegalArgumentException("chunkSize et overlap doivent etre fournis ensemble");
            }
        }
    }

    private String resolveChunkConfig(String strategy, Integer chunkSize, Integer overlap) {
        if (!hasChunkConfig(chunkSize, overlap)) {
            return strategy.toUpperCase();
        }
        return chunkSize + "_" + overlap;
    }

    private String resolveDocumentName(MultipartFile file) {
        String filename = file.getOriginalFilename();
        return filename != null && !filename.isBlank() ? filename : "unknown.pdf";
    }
}
