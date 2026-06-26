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
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentService implements IDocumentService {

    private final ParsingService parsingService;
    private final ChunkingStrategyFactory chunkingStrategyFactory;
    private final IChunkStorageService chunkStorageService;

    @Override
    public DocumentUploadResponseDto ingestReport(MultipartFile file, String strategy) throws Exception {
        return ingest(file, strategy, DocumentType.REPORT);
    }

    @Override
    public DocumentUploadResponseDto ingestRegulation(MultipartFile file, String strategy) throws Exception {
        return ingest(file, strategy, DocumentType.REGULATION);
    }

    private DocumentUploadResponseDto ingest(MultipartFile file, String strategy, DocumentType documentType) throws Exception {
        String document = resolveDocumentName(file);
        log.info("Ingestion {} → vector store {}", document, documentType.getValue());

        String markdown = parsingService.extractText(file);
        List<String> sections = chunkingStrategyFactory.getStrategy(strategy).chunkDocument(markdown);
        List<Chunk> chunks = buildChunks(sections);
        List<Chunk> stored = chunkStorageService.store(chunks, document, documentType);

        log.info("Document {} ingéré dans {} ({} chunks)", document, documentType.getValue(), stored.size());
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

    private String resolveDocumentName(MultipartFile file) {
        String filename = file.getOriginalFilename();
        return filename != null && !filename.isBlank() ? filename : "unknown.pdf";
    }
}
