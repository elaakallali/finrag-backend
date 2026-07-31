package com.talan.finrag.service.impl;

import com.talan.finrag.dto.DocumentChunkDto;
import com.talan.finrag.dto.DocumentUploadResponseDto;
import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.model.Chunk;
import com.talan.finrag.model.StoredDocumentInfo;
import com.talan.finrag.service.IChunkStorageService;
import com.talan.finrag.service.IDocumentService;
import com.talan.finrag.service.IIngestionHistoryService;
import com.talan.finrag.service.IStoredDocumentService;
import com.talan.finrag.util.PageMetadataResolver;
import com.talan.finrag.util.PageRange;
import com.talan.finrag.util.SectionBlock;
import com.talan.finrag.util.SectionSplitter;
import com.talan.finrag.util.TokenChunkingAdjuster;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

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
    private final IStoredDocumentService storedDocumentService;
    private final SectionSplitter sectionSplitter;
    private final PageMetadataResolver pageMetadataResolver;

    @Override
    public DocumentUploadResponseDto ingestReport(MultipartFile file, String strategy, Integer maxTokens, Integer overlapTokens) throws Exception {
        return ingest(file, strategy, DocumentType.REPORT, maxTokens, overlapTokens);
    }

    @Override
    public DocumentUploadResponseDto ingestRegulation(MultipartFile file, String strategy, Integer maxTokens, Integer overlapTokens) throws Exception {
        return ingest(file, strategy, DocumentType.REGULATION, maxTokens, overlapTokens);
    }

    @Override
    public DocumentUploadResponseDto ingestReportDynamic(MultipartFile file, String chunkingStrategy, Integer maxTokens, Integer overlapTokens) throws Exception {
        return ingestDynamic(file, chunkingStrategy, DocumentType.REPORT, maxTokens, overlapTokens);
    }

    @Override
    public DocumentUploadResponseDto ingestRegulationDynamic(MultipartFile file, String chunkingStrategy, Integer maxTokens, Integer overlapTokens) throws Exception {
        return ingestDynamic(file, chunkingStrategy, DocumentType.REGULATION, maxTokens, overlapTokens);
    }

    private DocumentUploadResponseDto ingest(MultipartFile file, String strategy, DocumentType documentType, Integer maxTokens, Integer overlapTokens) throws Exception {
        String document = resolveDocumentName(file);
        String ingestionKey = UUID.randomUUID().toString();
        log.info("Ingestion {} -> vector store {}", document, documentType.getValue());

        StoredDocumentInfo storedDocumentInfo = storedDocumentService.store(file, documentType);
        String markdown = parsingService.extractText(file);
        List<String> sections = chunkingStrategyFactory.getStrategy(strategy).chunkDocument(markdown);
        List<Chunk> chunks = tokenChunkingAdjuster.applyClassic(buildClassicChunks(sections, markdown, document), maxTokens, overlapTokens);
        List<Chunk> stored = chunkStorageService.store(
                chunks,
                document,
                documentType,
                buildStorageMetadata("classic", strategy, maxTokens, overlapTokens, ingestionKey)
        );
        ingestionHistoryService.record(
                document,
                documentType,
                stored.size(),
                strategy,
                maxTokens,
                overlapTokens,
                false,
                ingestionKey,
                storedDocumentInfo.path().toString(),
                storedDocumentInfo.contentType()
        );

        log.info("Document {} ingested into {} ({} chunks)", document, documentType.getValue(), stored.size());
        return new DocumentUploadResponseDto(
                "OK",
                document,
                ingestionKey,
                stored.size(),
                stored
        );
    }

    private DocumentUploadResponseDto ingestDynamic(MultipartFile file, String chunkingStrategy, DocumentType documentType, Integer maxTokens, Integer overlapTokens) throws Exception {
        String document = resolveDocumentName(file);
        String ingestionKey = UUID.randomUUID().toString();
        log.info("Dynamic ingestion {} -> vector store {} using {}", document, documentType.getValue(), chunkingStrategy);

        StoredDocumentInfo storedDocumentInfo = storedDocumentService.store(file, documentType);
        String markdown = parsingService.extractText(file);
        List<DocumentChunkDto> chunkDtos = dynamicChunkingFactory.chunk(markdown, document, chunkingStrategy, maxTokens, overlapTokens);
        List<Chunk> chunks = buildChunksFromDynamic(chunkDtos);
        List<Chunk> stored = chunkStorageService.store(
                chunks,
                document,
                documentType,
                buildStorageMetadata("dynamic", chunkingStrategy, maxTokens, overlapTokens, ingestionKey)
        );
        ingestionHistoryService.record(
                document,
                documentType,
                stored.size(),
                chunkingStrategy,
                maxTokens,
                overlapTokens,
                true,
                ingestionKey,
                storedDocumentInfo.path().toString(),
                storedDocumentInfo.contentType()
        );

        log.info("Document {} dynamically ingested into {} ({} chunks)", document, documentType.getValue(), stored.size());
        return new DocumentUploadResponseDto(
                "OK",
                document,
                ingestionKey,
                stored.size(),
                stored
        );
    }

    private List<Chunk> buildClassicChunks(List<String> sections, String markdown, String sourceName) {
        List<Chunk> result = new ArrayList<>();
        List<SectionBlock> sectionBlocks = resolveSectionBlocks(markdown);
        int preferredIndex = 0;

        for (int i = 0; i < sections.size(); i++) {
            String section = sections.get(i);
            String title = section
                    .split("\n")[0]
                    .replace("##", "")
                    .trim();
            String sectionBody = extractSectionBody(section);
            SectionMatch match = findMatchingSectionBlock(sectionBlocks, title, sectionBody, preferredIndex);
            if (match != null) {
                preferredIndex = match.index();
            }

            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put("sourceName", sourceName);
            metadata.put("sectionTitle", match != null ? match.block().title() : title);
            metadata.put("pageStart", match != null ? match.block().pageStart() : null);
            metadata.put("pageEnd", match != null ? match.block().pageEnd() : null);

            result.add(new Chunk(i, title, section, metadata));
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

            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put("chunkId", chunkDto.getChunkId());
            metadata.put("sourceName", chunkDto.getSourceName());
            metadata.put("sectionTitle", chunkDto.getSectionTitle());
            metadata.put("chunkType", chunkDto.getChunkType());
            metadata.put("pageStart", chunkDto.getPageStart());
            metadata.put("pageEnd", chunkDto.getPageEnd());

            result.add(new Chunk(i, title, chunkDto.getContent(), metadata));
        }

        return result;
    }

    private String resolveDocumentName(MultipartFile file) {
        String filename = file.getOriginalFilename();
        return filename != null && !filename.isBlank() ? filename : "unknown.pdf";
    }

    private List<SectionBlock> resolveSectionBlocks(String markdown) {
        Map<String, List<PageRange>> inferredPageRanges = pageMetadataResolver.loadSectionPageRangesFromPages();
        return sectionSplitter.splitIntoSections(markdown, inferredPageRanges);
    }

    private SectionMatch findMatchingSectionBlock(
            List<SectionBlock> sectionBlocks,
            String title,
            String sectionBody,
            int preferredIndex
    ) {
        if (sectionBlocks.isEmpty()) {
            return null;
        }

        String normalizedBody = normalizeForMatch(sectionBody);
        String normalizedTitle = normalizeForMatch(title);

        for (int offset = 0; offset < sectionBlocks.size(); offset++) {
            int index = (preferredIndex + offset) % sectionBlocks.size();
            SectionBlock candidate = sectionBlocks.get(index);
            String candidateBody = normalizeForMatch(candidate.content());

            if (!normalizedBody.isBlank() && candidateBody.contains(normalizedBody)) {
                return new SectionMatch(index, candidate);
            }
        }

        if (normalizedTitle.isBlank()) {
            return null;
        }

        for (int offset = 0; offset < sectionBlocks.size(); offset++) {
            int index = (preferredIndex + offset) % sectionBlocks.size();
            SectionBlock candidate = sectionBlocks.get(index);
            if (normalizeForMatch(candidate.title()).equals(normalizedTitle)) {
                return new SectionMatch(index, candidate);
            }
        }

        return null;
    }

    private String extractSectionBody(String section) {
        String normalized = section == null ? "" : section.replace("\r\n", "\n").replace('\r', '\n');
        int firstLineBreak = normalized.indexOf('\n');

        if (normalized.startsWith("## ") && firstLineBreak >= 0) {
            return normalized.substring(firstLineBreak + 1).trim();
        }

        return normalized.trim();
    }

    private String normalizeForMatch(String value) {
        if (value == null) {
            return "";
        }

        return value
                .replace("\r\n", "\n")
                .replace('\r', '\n')
                .replaceAll("\\s+", " ")
                .trim();
    }

    private record SectionMatch(int index, SectionBlock block) {
    }

    private Map<String, Object> buildStorageMetadata(
            String mode,
            String strategy,
            Integer maxTokens,
            Integer overlapTokens,
            String ingestionKey
    ) {
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("mode", mode);
        metadata.put("strategy", strategy);
        metadata.put("ingestionKey", ingestionKey);

        if (maxTokens != null) {
            metadata.put("maxTokens", maxTokens);
        }

        if (overlapTokens != null) {
            metadata.put("overlapTokens", overlapTokens);
        }

        return metadata;
    }
}
