package com.talan.finrag.service.impl;

import com.talan.finrag.dto.ChunkingConfig;
import com.talan.finrag.dto.DocumentUploadResponseDto;
import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.enums.IngestionStep;
import com.talan.finrag.model.Chunk;
import com.talan.finrag.service.IChunkStorageService;
import com.talan.finrag.service.IChunkingService;
import com.talan.finrag.service.IConversationService;
import com.talan.finrag.service.IDocumentService;
import com.talan.finrag.util.ChunkAssembler;
import com.talan.finrag.util.PageMetadataResolver;
import com.talan.finrag.util.PageRange;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentService implements IDocumentService {

    private final ParsingService parsingService;
    private final ChunkingStrategyFactory chunkingStrategyFactory;
    private final IChunkStorageService chunkStorageService;
    private final IConversationService conversationService;
    private final ChunkAssembler chunkAssembler;
    private final PageMetadataResolver pageMetadataResolver;

    @Override
    public DocumentUploadResponseDto ingestReport(
            MultipartFile file, String strategy, Integer maxTokens, Double overlapRatio, UUID conversationId) throws Exception {
        String document = resolveDocumentName(file);
        UUID resolvedConversationId = conversationService.getOrCreateForDocument(conversationId, document);
        String markdown = parsingService.extractText(file);
        return ingestFromMarkdown(document, DocumentType.REPORT, strategy, markdown, maxTokens, overlapRatio, resolvedConversationId);
    }

    @Override
    public DocumentUploadResponseDto ingestRegulationFromStoredFile(
            Path pdfPath, String documentName, String strategy, Consumer<IngestionStep> onStep) throws Exception {
        log.info("Ingestion {} → vector store {}", documentName, DocumentType.REGULATION.getValue());

        onStep.accept(IngestionStep.PARSING);
        String markdown = parsingService.extractText(pdfPath);

        onStep.accept(IngestionStep.CHUNKING);
        List<String> sections = chunkingStrategyFactory.getStrategy(strategy).chunkDocument(markdown);
        List<Chunk> chunks = chunkAssembler.fromSections(sections);

        onStep.accept(IngestionStep.EMBEDDING);
        List<Chunk> stored = chunkStorageService.store(chunks, null, documentName, DocumentType.REGULATION, null);

        log.info("Document {} ingéré dans {} ({} chunks)", documentName, DocumentType.REGULATION.getValue(), stored.size());
        return new DocumentUploadResponseDto("OK", documentName, stored.size(), stored, null);
    }

    private DocumentUploadResponseDto ingestFromMarkdown(
            String document, DocumentType documentType, String strategy, String markdown,
            Integer maxTokens, Double overlapRatio, UUID conversationId) {
        log.info("Ingestion {} → vector store {}", document, documentType.getValue());

        IChunkingService chunkingService = chunkingStrategyFactory.getStrategy(strategy);
        List<String> sections = maxTokens != null
                ? chunkingService.chunkDocument(markdown, new ChunkingConfig(
                maxTokens, overlapRatio != null ? overlapRatio : ChunkingConfig.DEFAULT_OVERLAP_RATIO))
                : chunkingService.chunkDocument(markdown);

        Map<String, List<PageRange>> pageRangesByTitle = pageMetadataResolver.loadSectionPageRangesFromPages();
        Map<String, AtomicInteger> titleOccurrences = new HashMap<>();

        List<Chunk> chunks = new ArrayList<>();
        List<Integer> pages = new ArrayList<>();

        for (int i = 0; i < sections.size(); i++) {
            String section = sections.get(i);
            String title = section
                    .split("\n")[0]
                    .replace("##", "")
                    .trim();

            chunks.add(new Chunk(i, title, section));

            PageRange pageRange = pageMetadataResolver.consumePageRange(title, pageRangesByTitle, titleOccurrences);
            pages.add(pageRange != null ? pageRange.start() : null);
        }

        List<Chunk> stored = chunkStorageService.store(chunks, pages, document, documentType, conversationId);

        log.info("Document {} ingéré dans {} ({} chunks)", document, documentType.getValue(), stored.size());
        return new DocumentUploadResponseDto("OK", document, stored.size(), stored, conversationId);
    }

    private String resolveDocumentName(MultipartFile file) {
        String filename = file.getOriginalFilename();
        return filename != null && !filename.isBlank() ? filename : "unknown.pdf";
    }
}