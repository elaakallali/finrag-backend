package com.talan.finrag.service.impl;

import com.talan.finrag.dto.DocumentChunkDto;
import com.talan.finrag.dto.DocumentUploadResponseDto;
import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.model.Chunk;
import com.talan.finrag.service.IChunkStorageService;
import com.talan.finrag.service.IDocumentService;
import com.talan.finrag.service.IIngestionHistoryService;
import com.talan.finrag.util.TokenChunkingAdjuster;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentService implements IDocumentService {

    private final ParsingService parsingService;
    private final ChunkingStrategyFactory chunkingStrategyFactory;
    private final IChunkStorageService chunkStorageService;
    private final DynamicChunkingFactory dynamicChunkingFactory;
    private final TokenChunkingAdjuster tokenChunkingAdjuster;
    private final IIngestionHistoryService ingestionHistoryService;

    @Override
    public DocumentUploadResponseDto ingestReport(MultipartFile file, String strategy, Integer maxTokens, Integer overlapTokens, String benchmarkRunId) throws Exception {
        return ingest(file, strategy, DocumentType.REPORT, maxTokens, overlapTokens, benchmarkRunId);
    }

    @Override
    public DocumentUploadResponseDto ingestRegulation(MultipartFile file, String strategy, Integer maxTokens, Integer overlapTokens, String benchmarkRunId) throws Exception {
        return ingest(file, strategy, DocumentType.REGULATION, maxTokens, overlapTokens, benchmarkRunId);
    }

    @Override
    public DocumentUploadResponseDto ingestReportDynamic(MultipartFile file, String chunkingStrategy, Integer maxTokens, Integer overlapTokens, String benchmarkRunId) throws Exception {
        return ingestDynamic(file, chunkingStrategy, DocumentType.REPORT, maxTokens, overlapTokens, benchmarkRunId);
    }

    @Override
    public DocumentUploadResponseDto ingestRegulationDynamic(MultipartFile file, String chunkingStrategy, Integer maxTokens, Integer overlapTokens, String benchmarkRunId) throws Exception {
        return ingestDynamic(file, chunkingStrategy, DocumentType.REGULATION, maxTokens, overlapTokens, benchmarkRunId);
    }

    private DocumentUploadResponseDto ingest(MultipartFile file, String strategy, DocumentType documentType, Integer maxTokens, Integer overlapTokens, String benchmarkRunId) throws Exception {
        String document = resolveDocumentName(file);
        log.info("Ingestion {} -> vector store {}", document, documentType.getValue());

        String markdown = parsingService.extractText(file);
        List<String> sections = chunkingStrategyFactory.getStrategy(strategy).chunkDocument(markdown);
        List<Chunk> chunks = tokenChunkingAdjuster.applyClassic(buildChunks(sections), maxTokens, overlapTokens);
        List<Chunk> stored = chunkStorageService.store(chunks, document, documentType,
                buildStorageMetadata("classic", strategy, maxTokens, overlapTokens, benchmarkRunId));
        ingestionHistoryService.record(document, documentType, stored.size(), strategy, maxTokens, overlapTokens, false);

        log.info("Document {} ingested into {} ({} chunks)", document, documentType.getValue(), stored.size());
        return new DocumentUploadResponseDto(
                "OK",
                document,
                stored.size(),
                stored
        );
    }

    private DocumentUploadResponseDto ingestDynamic(MultipartFile file, String chunkingStrategy, DocumentType documentType, Integer maxTokens, Integer overlapTokens, String benchmarkRunId) throws Exception {
        String document = resolveDocumentName(file);
        log.info("Dynamic ingestion {} -> vector store {} using {}", document, documentType.getValue(), chunkingStrategy);

        String markdown = parsingService.extractText(file);
        List<DocumentChunkDto> chunkDtos = dynamicChunkingFactory.chunk(markdown, document, chunkingStrategy, maxTokens, overlapTokens);
        List<Chunk> chunks = buildChunksFromDynamic(chunkDtos);
        List<Chunk> stored = chunkStorageService.store(chunks, document, documentType,
                buildStorageMetadata("dynamic", chunkingStrategy, maxTokens, overlapTokens, benchmarkRunId));
        ingestionHistoryService.record(document, documentType, stored.size(), chunkingStrategy, maxTokens, overlapTokens, true);

        log.info("Document {} dynamically ingested into {} ({} chunks)", document, documentType.getValue(), stored.size());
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

    private List<Chunk> buildChunksFromDynamic(List<DocumentChunkDto> chunkDtos) {
        List<Chunk> result = new ArrayList<>();

        for (int i = 0; i < chunkDtos.size(); i++) {
            DocumentChunkDto chunkDto = chunkDtos.get(i);
            String title = chunkDto.getSectionTitle() != null && !chunkDto.getSectionTitle().isBlank()
                    ? chunkDto.getSectionTitle()
                    : "Chunk " + (i + 1);

            result.add(new Chunk(i, title, chunkDto.getContent()));
        }

        return result;
    }

    private String resolveDocumentName(MultipartFile file) {
        String filename = file.getOriginalFilename();
        return filename != null && !filename.isBlank() ? filename : "unknown.pdf";
    }

    private Map<String, Object> buildStorageMetadata(
            String mode,
            String method,
            Integer maxTokens,
            Integer overlapTokens,
            String benchmarkRunId
    ) {
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("mode", mode);
        metadata.put("method", method);

        if (maxTokens != null) {
            metadata.put("maxTokens", maxTokens);
        }

        if (overlapTokens != null) {
            metadata.put("overlapTokens", overlapTokens);
        }

        if (benchmarkRunId != null && !benchmarkRunId.isBlank()) {
            metadata.put("benchmarkRunId", benchmarkRunId);
        }

        return metadata;
    }
}
