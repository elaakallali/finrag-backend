package com.talan.finrag.controller;

import com.talan.finrag.dto.DocumentChunkDto;
import com.talan.finrag.dto.DocumentPageDto;
import com.talan.finrag.dto.DocumentSummaryDto;
import com.talan.finrag.dto.IngestionResponseDto;
import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.model.Chunk;
import com.talan.finrag.service.IChunkingService;
import com.talan.finrag.service.IDocumentHistoryService;
import com.talan.finrag.service.IDynamicChunkingService;
import com.talan.finrag.service.IParsingService;
import com.talan.finrag.service.impl.ChunkingStrategyFactory;
import com.talan.finrag.service.impl.ParsingService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class DocumentController {

    private final ParsingService parsingService;
    private final ChunkingStrategyFactory chunkingStrategyFactory;
    private final IParsingService parsingServiceV2;
    private final IDynamicChunkingService dynamicChunkingService;
    private final IDocumentHistoryService documentHistoryService;

    @GetMapping("/documents")
    public ResponseEntity<DocumentPageDto> listDocuments(
            @RequestParam(required = false) String name,
            @RequestParam(defaultValue = "0") int page
    ) {
        return ResponseEntity.ok(documentHistoryService.listDocuments(name, page));
    }

    @DeleteMapping("/documents/{id}")
    public ResponseEntity<Void> deleteDocument(@PathVariable UUID id) {
        documentHistoryService.deleteDocument(id);
        return ResponseEntity.noContent().build();
    }

    // Affichage du PDF dans le navigateur (utilise par Angular)
    @GetMapping(value = "/documents/{id}/view", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> viewDocument(@PathVariable UUID id) {
        byte[] fileData = documentHistoryService.getDocumentBytes(id);
        String filename = documentHistoryService.getDocumentFilename(id);

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + filename + "\"")
                .body(fileData);
    }

    // Telechargement du PDF
    @GetMapping(value = "/documents/{id}/download", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> downloadDocument(@PathVariable UUID id) {
        byte[] fileData = documentHistoryService.getDocumentBytes(id);
        String filename = documentHistoryService.getDocumentFilename(id);

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .body(fileData);
    }

    // Ancien endpoint conserve pour compatibilite Angular
    @GetMapping("/documents/{id}/file")
    public ResponseEntity<Resource> getDocumentFile(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "false") boolean download
    ) {
        Resource file = documentHistoryService.getDocumentFile(id);
        String filename = documentHistoryService.getDocumentFilename(id);
        String disposition = download ? "attachment" : "inline";

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition + "; filename=\"" + filename + "\"")
                .body(file);
    }

    @PostMapping("/upload")
    public ResponseEntity<List<Chunk>> uploadDocument(
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "MIXED") String strategy
    ) throws Exception {
        String markdown = parsingService.extractText(file);
        IChunkingService chunkingService = chunkingStrategyFactory.getStrategy(strategy);
        List<String> sections = chunkingService.chunkDocument(markdown);
        return ResponseEntity.ok(buildChunks(sections));
    }

    @PostMapping("/upload/chunks")
    public ResponseEntity<List<Chunk>> uploadDocumentChunks(
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "MIXED") String strategy
    ) throws Exception {
        String markdown = parsingService.extractText(file);
        IChunkingService chunkingService = chunkingStrategyFactory.getStrategy(strategy);
        List<String> sections = chunkingService.chunkDocument(markdown);
        return ResponseEntity.ok(buildChunks(sections));
    }

    @PostMapping("/report/ingest")
    public ResponseEntity<IngestionResponseDto> ingestReport(
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "MIXED") String strategy,
            @RequestParam(required = false) Integer chunkSize,
            @RequestParam(required = false) Integer overlap
    ) {
        IngestionResponseDto response = documentHistoryService.ingest(
                file,
                DocumentType.REPORT,
                strategy,
                chunkSize,
                overlap
        );
        return toIngestionResponse(response);
    }

    @PostMapping("/regulation/ingest")
    public ResponseEntity<IngestionResponseDto> ingestRegulation(
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "MIXED") String strategy,
            @RequestParam(required = false) Integer chunkSize,
            @RequestParam(required = false) Integer overlap
    ) {
        IngestionResponseDto response = documentHistoryService.ingest(
                file,
                DocumentType.REGULATION,
                strategy,
                chunkSize,
                overlap
        );
        return toIngestionResponse(response);
    }

    @PostMapping(
            value = "/upload/raw",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = "text/plain;charset=UTF-8"
    )
    public ResponseEntity<String> uploadDocumentRaw(@RequestParam("file") MultipartFile file) throws Exception {
        return ResponseEntity.ok()
                .contentType(MediaType.TEXT_PLAIN)
                .body(parsingServiceV2.extractText(file));
    }

    @PostMapping(
            value = "/upload/dynamic-chunks",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE + ";charset=UTF-8"
    )
    public ResponseEntity<List<DocumentChunkDto>> uploadDocumentDynamicChunks(
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "markdown") String chunkingStrategy
    ) throws Exception {
        String markdown = parsingServiceV2.extractText(file);
        return ResponseEntity.ok(dynamicChunkingService.chunk(markdown, file.getOriginalFilename(), chunkingStrategy));
    }

    private ResponseEntity<IngestionResponseDto> toIngestionResponse(IngestionResponseDto response) {
        if (response.success()) {
            return ResponseEntity.status(HttpStatus.CREATED).body(response);
        }
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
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
}
