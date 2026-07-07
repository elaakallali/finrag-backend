package com.talan.finrag.service.impl;

import com.talan.finrag.dto.DocumentUploadResponseDto;
import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.enums.IngestionStep;
import com.talan.finrag.model.Chunk;
import com.talan.finrag.service.IChunkStorageService;
import com.talan.finrag.service.IDocumentService;
import com.talan.finrag.util.ChunkAssembler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentService implements IDocumentService {

    private final ParsingService parsingService;
    private final ChunkingStrategyFactory chunkingStrategyFactory;
    private final IChunkStorageService chunkStorageService;
    private final ChunkAssembler chunkAssembler;

    @Override
    public DocumentUploadResponseDto ingestReport(MultipartFile file, String strategy) throws Exception {
        String document = resolveDocumentName(file);
        String markdown = parsingService.extractText(file);
        return ingestFromMarkdown(document, DocumentType.REPORT, strategy, markdown);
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
        List<Chunk> stored = chunkStorageService.store(chunks, documentName, DocumentType.REGULATION);

        log.info("Document {} ingéré dans {} ({} chunks)", documentName, DocumentType.REGULATION.getValue(), stored.size());
        return new DocumentUploadResponseDto("OK", documentName, stored.size(), stored);
    }

    private DocumentUploadResponseDto ingestFromMarkdown(String document, DocumentType documentType, String strategy, String markdown) {
        log.info("Ingestion {} → vector store {}", document, documentType.getValue());

        List<String> sections = chunkingStrategyFactory.getStrategy(strategy).chunkDocument(markdown);
        List<Chunk> chunks = chunkAssembler.fromSections(sections);
        List<Chunk> stored = chunkStorageService.store(chunks, document, documentType);

        log.info("Document {} ingéré dans {} ({} chunks)", document, documentType.getValue(), stored.size());
        return new DocumentUploadResponseDto(
                "OK",
                document,
                stored.size(),
                stored
        );
    }

    private String resolveDocumentName(MultipartFile file) {
        String filename = file.getOriginalFilename();
        return filename != null && !filename.isBlank() ? filename : "unknown.pdf";
    }
}
