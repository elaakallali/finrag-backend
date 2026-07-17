package com.talan.finrag.controller;

import com.talan.finrag.dto.DocumentChunkDto;
import com.talan.finrag.dto.DocumentUploadResponseDto;
import com.talan.finrag.dto.IngestionHistoryPageDto;
import com.talan.finrag.dto.IngestionJobCreatedDto;
import com.talan.finrag.dto.IngestionJobStatusDto;
import com.talan.finrag.dto.IngestionResponseDto;
import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.enums.IngestionStep;
import com.talan.finrag.model.Chunk;
import com.talan.finrag.repository.IngestionHistoryRepository;
import com.talan.finrag.repository.IngestionHistoryRepository.IngestionHistoryRecord;
import com.talan.finrag.service.IChunkStorageService;
import com.talan.finrag.service.IChunkingService;
import com.talan.finrag.service.IDocumentService;
import com.talan.finrag.service.IDynamicChunkingService;
import com.talan.finrag.service.IParsingService;
import com.talan.finrag.service.impl.ChunkingStrategyFactory;
import com.talan.finrag.service.impl.IngestionJobRegistry;
import com.talan.finrag.service.impl.ParsingService;
import com.talan.finrag.service.impl.PdfStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.FileSystemResource;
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

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutorService;

@Slf4j
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class DocumentController {

    private final ParsingService parsingService;
    private final ChunkingStrategyFactory chunkingStrategyFactory;
    private final IParsingService parsingServiceV2;
    private final IDynamicChunkingService dynamicChunkingService;
    private final IDocumentService documentService;
    private final IngestionHistoryRepository ingestionHistoryRepository;
    private final PdfStorageService pdfStorageService;
    private final IChunkStorageService chunkStorageService;
    private final IngestionJobRegistry ingestionJobRegistry;
    private final ExecutorService ingestionExecutor;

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
            @RequestParam(required = false) Integer maxTokens,
            @RequestParam(required = false) Double overlapRatio
    ) {
        long start = System.currentTimeMillis();
        try {
            DocumentUploadResponseDto result = documentService.ingestReport(file, strategy, maxTokens, overlapRatio);
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(IngestionResponseDto.ok(System.currentTimeMillis() - start, result.totalChunks()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(IngestionResponseDto.fail(System.currentTimeMillis() - start, e.getMessage()));
        }
    }

    @PostMapping("/regulation/ingest")
    public ResponseEntity<IngestionJobCreatedDto> ingestRegulation(
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "MIXED") String strategy,
            @RequestParam(required = false) String regulationType
    ) throws IOException {
        String documentName = file.getOriginalFilename();
        // Le fichier multipart doit être copié pendant la requête : Spring nettoie son fichier
        // temporaire sitôt la requête terminée, donc ça ne peut pas attendre le thread asynchrone.
        String storedFilePath = pdfStorageService.store(file);
        String jobId = ingestionJobRegistry.create(documentName);

        ingestionExecutor.submit(() -> runIngestion(jobId, storedFilePath, documentName, strategy, regulationType));

        return ResponseEntity.accepted().body(new IngestionJobCreatedDto(jobId));
    }

    private void runIngestion(String jobId, String storedFilePath, String documentName, String strategy, String regulationType) {
        try {
            DocumentUploadResponseDto result = documentService.ingestRegulationFromStoredFile(
                    Path.of(storedFilePath), documentName, strategy,
                    step -> ingestionJobRegistry.updateStep(jobId, step));

            ingestionJobRegistry.updateStep(jobId, IngestionStep.STORING);
            Long historyId = ingestionHistoryRepository.insert(
                    documentName, regulationType, strategy, result.totalChunks(), true, null, storedFilePath);

            ingestionJobRegistry.complete(jobId, historyId);
        } catch (Exception e) {
            log.error("Ingestion {} ({}) a échoué", jobId, documentName, e);
            pdfStorageService.delete(storedFilePath);
            ingestionHistoryRepository.insert(documentName, regulationType, strategy, 0, false, e.getMessage(), null);
            ingestionJobRegistry.fail(jobId, e.getMessage());
        }
    }

    @GetMapping("/regulation/ingest/{jobId}/status")
    public ResponseEntity<IngestionJobStatusDto> getIngestionStatus(@PathVariable String jobId) {
        return ingestionJobRegistry.get(jobId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/regulation/history")
    public ResponseEntity<IngestionHistoryPageDto> getRegulationHistory(
            @RequestParam(required = false) String search,
            @RequestParam(required = false, defaultValue = "createdAt") String sortBy,
            @RequestParam(required = false, defaultValue = "desc") String sortDir,
            @RequestParam(required = false, defaultValue = "0") int page,
            @RequestParam(required = false, defaultValue = "4") int size
    ) {
        IngestionHistoryRepository.Page result = ingestionHistoryRepository.findPage(search, sortBy, sortDir, page, size);
        return ResponseEntity.ok(new IngestionHistoryPageDto(result.content(), result.totalElements(), page, size));
    }

    @DeleteMapping("/regulation/{id}")
    public ResponseEntity<Void> deleteRegulation(@PathVariable Long id) {
        Optional<IngestionHistoryRecord> record = ingestionHistoryRepository.findById(id);
        if (record.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        IngestionHistoryRecord entry = record.get();
        chunkStorageService.deleteByDocument(entry.documentName(), DocumentType.REGULATION);
        pdfStorageService.delete(entry.filePath());
        ingestionHistoryRepository.deleteById(id);

        log.info("Ingestion {} ({}) supprimée", id, entry.documentName());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/regulation/{id}/pdf")
    public ResponseEntity<Resource> getRegulationPdf(@PathVariable Long id) throws Exception {
        Optional<IngestionHistoryRecord> record = ingestionHistoryRepository.findById(id);
        if (record.isEmpty() || record.get().filePath() == null) {
            return ResponseEntity.notFound().build();
        }

        Path pdfPath = Path.of(record.get().filePath());
        if (!Files.exists(pdfPath)) {
            return ResponseEntity.notFound().build();
        }

        String safeFilename = sanitizeFilename(record.get().documentName());
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + safeFilename + "\"")
                .body(new FileSystemResource(pdfPath));
    }

    private String sanitizeFilename(String filename) {
        if (filename == null) {
            return "document.pdf";
        }
        return filename.replaceAll("[\\r\\n\"]", "_");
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
