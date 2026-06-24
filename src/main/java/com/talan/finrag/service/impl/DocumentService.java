package com.talan.finrag.service.impl;

import com.talan.finrag.dto.DocumentUploadResponseDto;
import com.talan.finrag.service.IChunkStorageService;
import com.talan.finrag.service.IChunkingService;
import com.talan.finrag.service.IDocumentService;
import com.talan.finrag.service.IParsingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentService implements IDocumentService {

    private final IParsingService parsingService;
    private final IChunkingService chunkingService;
    private final IChunkStorageService chunkStorageService;

    @Override
    public DocumentUploadResponseDto upload(MultipartFile file) throws Exception {
        String document = resolveDocumentName(file);
        log.info("Traitement du documentt {}", document);

        String markdown = parsingService.extractText(file);
        var drafts = chunkingService.chunk(markdown);
        var chunks = chunkStorageService.store(drafts, document);

        log.info("Document {} traité avec succès ({} chunks)", document, chunks.size());
        return new DocumentUploadResponseDto(
                "OK",
                document,
                chunks.size(),
                chunks
        );
    }

    private String resolveDocumentName(MultipartFile file) {
        String filename = file.getOriginalFilename();
        return filename != null && !filename.isBlank() ? filename : "unknownn.pdf";
    }
}
