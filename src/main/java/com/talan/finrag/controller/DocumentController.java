package com.talan.finrag.controller;

import com.talan.finrag.dto.DocumentChunkDto;
import com.talan.finrag.dto.BenchmarkResponseDto;
import com.talan.finrag.dto.DocumentUploadResponseDto;
import com.talan.finrag.dto.IngestionJobStartResponseDto;
import com.talan.finrag.dto.IngestionProgressResponseDto;
import com.talan.finrag.dto.IngestionResponseDto;
import com.talan.finrag.dto.IngestionHistoryDto;
import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.model.Chunk;
import com.talan.finrag.service.IBenchmarkService;
import com.talan.finrag.service.IAsyncIngestionService;
import com.talan.finrag.service.IChunkStorageService;
import com.talan.finrag.service.IChunkingService;
import com.talan.finrag.service.IDocumentService;
import com.talan.finrag.service.IDynamicChunkingFactory;
import com.talan.finrag.service.IIngestionHistoryService;
import com.talan.finrag.service.IParsingService;
import com.talan.finrag.service.IStoredDocumentService;
import com.talan.finrag.service.impl.ChunkingStrategyFactory;
import com.talan.finrag.service.impl.ParsingService;
import com.talan.finrag.util.InMemoryMultipartFile;
import com.talan.finrag.util.TokenChunkingAdjuster;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class DocumentController {

    private final ParsingService parsingService;
    private final ChunkingStrategyFactory chunkingStrategyFactory;
    private final IParsingService parsingServiceV2;
    private final IDynamicChunkingFactory dynamicChunkingFactory;
    private final IDocumentService documentService;
    private final TokenChunkingAdjuster tokenChunkingAdjuster;
    private final IBenchmarkService benchmarkService;
    private final IIngestionHistoryService ingestionHistoryService;
    private final IAsyncIngestionService asyncIngestionService;
    private final IStoredDocumentService storedDocumentService;
    private final IChunkStorageService chunkStorageService;

    @PostMapping("/upload")
    public Mono<ResponseEntity<List<Chunk>>> uploadDocument(
            @RequestPart("file") FilePart file,
            @RequestParam(defaultValue = "MIXED") String strategy,
            @RequestParam(required = false) Integer maxTokens,
            @RequestParam(required = false, defaultValue = "0") Integer overlapTokens
    ) {
        return InMemoryMultipartFile.fromFilePart(file)
                .flatMap(multipartFile -> runBlocking(() -> {
                    String markdown = parsingService.extractText(multipartFile);
                    IChunkingService chunkingService = chunkingStrategyFactory.getStrategy(strategy);
                    List<String> sections = chunkingService.chunkDocument(markdown);
                    return ResponseEntity.ok(tokenChunkingAdjuster.applyClassic(buildChunks(sections), maxTokens, overlapTokens));
                }));
    }

    @PostMapping("/upload/chunks")
    public Mono<ResponseEntity<List<Chunk>>> uploadDocumentChunks(
            @RequestPart("file") FilePart file,
            @RequestParam(defaultValue = "MIXED") String strategy,
            @RequestParam(required = false) Integer maxTokens,
            @RequestParam(required = false, defaultValue = "0") Integer overlapTokens
    ) {
        return InMemoryMultipartFile.fromFilePart(file)
                .flatMap(multipartFile -> runBlocking(() -> {
                    String markdown = parsingService.extractText(multipartFile);
                    IChunkingService chunkingService = chunkingStrategyFactory.getStrategy(strategy);
                    List<String> sections = chunkingService.chunkDocument(markdown);
                    return ResponseEntity.ok(tokenChunkingAdjuster.applyClassic(buildChunks(sections), maxTokens, overlapTokens));
                }));
    }

    @PostMapping("/report/ingest")
    public Mono<ResponseEntity<IngestionResponseDto>> ingestReport(
            @RequestPart("file") FilePart file,
            @RequestParam(defaultValue = "SEMANTIC") String strategy,
            @RequestParam(required = false) Integer maxTokens,
            @RequestParam(required = false, defaultValue = "0") Integer overlapTokens
    ) {
        return InMemoryMultipartFile.fromFilePart(file)
                .flatMap(multipartFile -> runBlocking(() -> {
                    long start = System.currentTimeMillis();
                    try {
                        DocumentUploadResponseDto result = documentService.ingestReport(multipartFile, strategy, maxTokens, overlapTokens);
                        return ResponseEntity.status(HttpStatus.CREATED)
                                .body(IngestionResponseDto.ok(System.currentTimeMillis() - start, result.totalChunks()));
                    } catch (Exception e) {
                        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                                .body(IngestionResponseDto.fail(System.currentTimeMillis() - start, e.getMessage()));
                    }
                }));
    }

    @PostMapping("/report/ingest/details")
    public Mono<ResponseEntity<DocumentUploadResponseDto>> ingestReportDetails(
            @RequestPart("file") FilePart file,
            @RequestParam(defaultValue = "SEMANTIC") String strategy,
            @RequestParam(required = false) Integer maxTokens,
            @RequestParam(required = false, defaultValue = "0") Integer overlapTokens
    ) {
        return InMemoryMultipartFile.fromFilePart(file)
                .flatMap(multipartFile -> runBlocking(() -> ResponseEntity.status(HttpStatus.CREATED)
                        .body(documentService.ingestReport(multipartFile, strategy, maxTokens, overlapTokens))));
    }

    @PostMapping("/report/ingest/dynamic")
    public Mono<ResponseEntity<IngestionResponseDto>> ingestReportDynamic(
            @RequestPart("file") FilePart file,
            @RequestParam(defaultValue = "markdown") String chunkingStrategy,
            @RequestParam(required = false) Integer maxTokens,
            @RequestParam(required = false, defaultValue = "0") Integer overlapTokens
    ) {
        return InMemoryMultipartFile.fromFilePart(file)
                .flatMap(multipartFile -> runBlocking(() -> {
                    long start = System.currentTimeMillis();
                    try {
                        DocumentUploadResponseDto result = documentService.ingestReportDynamic(multipartFile, chunkingStrategy, maxTokens, overlapTokens);
                        return ResponseEntity.status(HttpStatus.CREATED)
                                .body(IngestionResponseDto.ok(System.currentTimeMillis() - start, result.totalChunks()));
                    } catch (Exception e) {
                        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                                .body(IngestionResponseDto.fail(System.currentTimeMillis() - start, e.getMessage()));
                    }
                }));
    }

    @PostMapping("/report/ingest/async")
    public Mono<ResponseEntity<IngestionJobStartResponseDto>> ingestReportAsync(
            @RequestPart("file") FilePart file,
            @RequestParam(defaultValue = "SEMANTIC") String strategy,
            @RequestParam(required = false) Integer maxTokens,
            @RequestParam(required = false, defaultValue = "0") Integer overlapTokens
    ) {
        return InMemoryMultipartFile.fromFilePart(file)
                .flatMap(multipartFile -> runBlocking(() -> ResponseEntity.status(HttpStatus.ACCEPTED)
                        .body(asyncIngestionService.startReportIngestion(multipartFile, strategy, maxTokens, overlapTokens))));
    }

    @PostMapping("/report/ingest/dynamic/async")
    public Mono<ResponseEntity<IngestionJobStartResponseDto>> ingestReportDynamicAsync(
            @RequestPart("file") FilePart file,
            @RequestParam(defaultValue = "markdown") String chunkingStrategy,
            @RequestParam(required = false) Integer maxTokens,
            @RequestParam(required = false, defaultValue = "0") Integer overlapTokens
    ) {
        return InMemoryMultipartFile.fromFilePart(file)
                .flatMap(multipartFile -> runBlocking(() -> ResponseEntity.status(HttpStatus.ACCEPTED)
                        .body(asyncIngestionService.startReportDynamicIngestion(multipartFile, chunkingStrategy, maxTokens, overlapTokens))));
    }

    @GetMapping("/report/ingest/progress/{jobId}")
    public ResponseEntity<IngestionProgressResponseDto> getReportIngestionProgress(
            @PathVariable String jobId
    ) {
        return asyncIngestionService.getProgress(jobId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/report/ingest/cancel/{jobId}")
    public ResponseEntity<Void> cancelReportIngestion(@PathVariable String jobId) {
        return asyncIngestionService.cancelJob(jobId)
                ? ResponseEntity.noContent().build()
                : ResponseEntity.notFound().build();
    }

    @PostMapping("/report/ingest/dynamic/details")
    public Mono<ResponseEntity<DocumentUploadResponseDto>> ingestReportDynamicDetails(
            @RequestPart("file") FilePart file,
            @RequestParam(defaultValue = "markdown") String chunkingStrategy,
            @RequestParam(required = false) Integer maxTokens,
            @RequestParam(required = false, defaultValue = "0") Integer overlapTokens
    ) {
        return InMemoryMultipartFile.fromFilePart(file)
                .flatMap(multipartFile -> runBlocking(() -> ResponseEntity.status(HttpStatus.CREATED)
                        .body(documentService.ingestReportDynamic(multipartFile, chunkingStrategy, maxTokens, overlapTokens))));
    }

    @PostMapping("/regulation/ingest")
    public Mono<ResponseEntity<IngestionResponseDto>> ingestRegulation(
            @RequestPart("file") FilePart file,
            @RequestParam(defaultValue = "SEMANTIC") String strategy,
            @RequestParam(required = false) Integer maxTokens,
            @RequestParam(required = false, defaultValue = "0") Integer overlapTokens
    ) {
        return InMemoryMultipartFile.fromFilePart(file)
                .flatMap(multipartFile -> runBlocking(() -> {
                    long start = System.currentTimeMillis();
                    try {
                        DocumentUploadResponseDto result = documentService.ingestRegulation(multipartFile, strategy, maxTokens, overlapTokens);
                        return ResponseEntity.status(HttpStatus.CREATED)
                                .body(IngestionResponseDto.ok(System.currentTimeMillis() - start, result.totalChunks()));
                    } catch (Exception e) {
                        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                                .body(IngestionResponseDto.fail(System.currentTimeMillis() - start, e.getMessage()));
                    }
                }));
    }

    @PostMapping("/regulation/ingest/details")
    public Mono<ResponseEntity<DocumentUploadResponseDto>> ingestRegulationDetails(
            @RequestPart("file") FilePart file,
            @RequestParam(defaultValue = "SEMANTIC") String strategy,
            @RequestParam(required = false) Integer maxTokens,
            @RequestParam(required = false, defaultValue = "0") Integer overlapTokens
    ) {
        return InMemoryMultipartFile.fromFilePart(file)
                .flatMap(multipartFile -> runBlocking(() -> ResponseEntity.status(HttpStatus.CREATED)
                        .body(documentService.ingestRegulation(multipartFile, strategy, maxTokens, overlapTokens))));
    }

    @PostMapping("/regulation/ingest/dynamic")
    public Mono<ResponseEntity<IngestionResponseDto>> ingestRegulationDynamic(
            @RequestPart("file") FilePart file,
            @RequestParam(defaultValue = "markdown") String chunkingStrategy,
            @RequestParam(required = false) Integer maxTokens,
            @RequestParam(required = false, defaultValue = "0") Integer overlapTokens
    ) {
        return InMemoryMultipartFile.fromFilePart(file)
                .flatMap(multipartFile -> runBlocking(() -> {
                    long start = System.currentTimeMillis();
                    try {
                        DocumentUploadResponseDto result = documentService.ingestRegulationDynamic(multipartFile, chunkingStrategy, maxTokens, overlapTokens);
                        return ResponseEntity.status(HttpStatus.CREATED)
                                .body(IngestionResponseDto.ok(System.currentTimeMillis() - start, result.totalChunks()));
                    } catch (Exception e) {
                        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                                .body(IngestionResponseDto.fail(System.currentTimeMillis() - start, e.getMessage()));
                    }
                }));
    }

    @PostMapping("/regulation/ingest/async")
    public Mono<ResponseEntity<IngestionJobStartResponseDto>> ingestRegulationAsync(
            @RequestPart("file") FilePart file,
            @RequestParam(defaultValue = "SEMANTIC") String strategy,
            @RequestParam(required = false) Integer maxTokens,
            @RequestParam(required = false, defaultValue = "0") Integer overlapTokens
    ) {
        return InMemoryMultipartFile.fromFilePart(file)
                .flatMap(multipartFile -> runBlocking(() -> ResponseEntity.status(HttpStatus.ACCEPTED)
                        .body(asyncIngestionService.startRegulationIngestion(multipartFile, strategy, maxTokens, overlapTokens))));
    }

    @PostMapping("/regulation/ingest/dynamic/async")
    public Mono<ResponseEntity<IngestionJobStartResponseDto>> ingestRegulationDynamicAsync(
            @RequestPart("file") FilePart file,
            @RequestParam(defaultValue = "markdown") String chunkingStrategy,
            @RequestParam(required = false) Integer maxTokens,
            @RequestParam(required = false, defaultValue = "0") Integer overlapTokens
    ) {
        return InMemoryMultipartFile.fromFilePart(file)
                .flatMap(multipartFile -> runBlocking(() -> ResponseEntity.status(HttpStatus.ACCEPTED)
                        .body(asyncIngestionService.startRegulationDynamicIngestion(multipartFile, chunkingStrategy, maxTokens, overlapTokens))));
    }

    @GetMapping("/regulation/ingest/progress/{jobId}")
    public ResponseEntity<IngestionProgressResponseDto> getRegulationIngestionProgress(
            @PathVariable String jobId
    ) {
        return asyncIngestionService.getProgress(jobId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/regulation/ingest/cancel/{jobId}")
    public ResponseEntity<Void> cancelRegulationIngestion(@PathVariable String jobId) {
        return asyncIngestionService.cancelJob(jobId)
                ? ResponseEntity.noContent().build()
                : ResponseEntity.notFound().build();
    }

    @PostMapping("/regulation/ingest/dynamic/details")
    public Mono<ResponseEntity<DocumentUploadResponseDto>> ingestRegulationDynamicDetails(
            @RequestPart("file") FilePart file,
            @RequestParam(defaultValue = "markdown") String chunkingStrategy,
            @RequestParam(required = false) Integer maxTokens,
            @RequestParam(required = false, defaultValue = "0") Integer overlapTokens
    ) {
        return InMemoryMultipartFile.fromFilePart(file)
                .flatMap(multipartFile -> runBlocking(() -> ResponseEntity.status(HttpStatus.CREATED)
                        .body(documentService.ingestRegulationDynamic(multipartFile, chunkingStrategy, maxTokens, overlapTokens))));
    }

    @GetMapping("/regulation/history")
    public ResponseEntity<List<IngestionHistoryDto>> getRegulationHistory() {
        return ResponseEntity.ok(ingestionHistoryService.getHistory(DocumentType.REGULATION));
    }

    @GetMapping("/regulation/history/{id}/view")
    public ResponseEntity<Resource> viewRegulationHistoryFile(@PathVariable Long id) {
        return buildStoredFileResponse(id, DocumentType.REGULATION, false);
    }

    @GetMapping("/regulation/history/{id}/download")
    public ResponseEntity<Resource> downloadRegulationHistoryFile(@PathVariable Long id) {
        return buildStoredFileResponse(id, DocumentType.REGULATION, true);
    }

    @PostMapping("/regulation/history/{id}/delete")
    public ResponseEntity<Void> deleteRegulationHistoryEntry(@PathVariable Long id) {
        var history = ingestionHistoryService.getHistoryEntry(id, DocumentType.REGULATION);
        if (history == null) {
            return ResponseEntity.noContent().build();
        }
        chunkStorageService.deleteByIngestionKey(DocumentType.REGULATION, history.ingestionKey());
        storedDocumentService.deleteQuietly(history.storedFilePath());
        ingestionHistoryService.deleteHistoryEntry(id, DocumentType.REGULATION);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/report/history")
    public ResponseEntity<List<IngestionHistoryDto>> getReportHistory() {
        return ResponseEntity.ok(ingestionHistoryService.getHistory(DocumentType.REPORT));
    }

    @PostMapping(
            value = "/upload/raw",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = "text/plain;charset=UTF-8"
    )
    public Mono<ResponseEntity<String>> uploadDocumentRaw(@RequestPart("file") FilePart file) {
        return InMemoryMultipartFile.fromFilePart(file)
                .flatMap(multipartFile -> runBlocking(() -> ResponseEntity.ok()
                        .contentType(MediaType.TEXT_PLAIN)
                        .body(parsingServiceV2.extractText(multipartFile))));
    }

    @PostMapping(
            value = "/upload/dynamic-chunks",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE + ";charset=UTF-8"
    )
    public Mono<ResponseEntity<List<DocumentChunkDto>>> uploadDocumentDynamicChunks(
            @RequestPart("file") FilePart file,
            @RequestParam(defaultValue = "markdown") String chunkingStrategy,
            @RequestParam(required = false) Integer maxTokens,
            @RequestParam(required = false, defaultValue = "0") Integer overlapTokens
    ) {
        return InMemoryMultipartFile.fromFilePart(file)
                .flatMap(multipartFile -> runBlocking(() -> {
                    String markdown = parsingServiceV2.extractText(multipartFile);
                    return ResponseEntity.ok(dynamicChunkingFactory.chunk(
                            markdown,
                            multipartFile.getOriginalFilename(),
                            chunkingStrategy,
                            maxTokens,
                            overlapTokens
                    ));
                }));
    }

    @PostMapping(
            value = "/report/benchmark",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public Mono<ResponseEntity<BenchmarkResponseDto>> benchmarkReport(
            @RequestPart("file") FilePart file,
            @RequestPart("questionsFile") FilePart questionsFile,
            @RequestParam("strategies") List<String> strategies,
            @RequestParam("chunkSizesTokens") List<Integer> chunkSizesTokens,
            @RequestParam(value = "overlapRatio", required = false) List<Double> overlapRatios,
            @RequestParam(defaultValue = "5") int topK,
            @RequestParam(defaultValue = "dynamic") String mode
    ) {
        return Mono.zip(
                        InMemoryMultipartFile.fromFilePart(file),
                        InMemoryMultipartFile.fromFilePart(questionsFile)
                )
                .flatMap(tuple -> runBlocking(() -> ResponseEntity.ok(benchmarkService.benchmarkReport(
                        tuple.getT1(),
                        tuple.getT2(),
                        strategies,
                        chunkSizesTokens,
                        overlapRatios,
                        topK,
                        mode
                ))));
    }

    private <T> Mono<ResponseEntity<T>> runBlocking(Callable<ResponseEntity<T>> action) {
        return Mono.fromCallable(action).subscribeOn(Schedulers.boundedElastic());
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

    private ResponseEntity<Resource> buildStoredFileResponse(Long id, DocumentType documentType, boolean asAttachment) {
        var history = ingestionHistoryService.getHistoryEntry(id, documentType);
        Resource resource = storedDocumentService.loadAsResource(history.storedFilePath());

        String filename = history.documentName() != null && !history.documentName().isBlank()
                ? history.documentName()
                : resource.getFilename();

        ResponseEntity.BodyBuilder builder = ResponseEntity.ok()
                .contentType(resolveMediaType(history.storedContentType()));

        if (asAttachment) {
            builder.header("Content-Disposition", "attachment; filename=\"" + filename + "\"");
        } else {
            builder.header("Content-Disposition", "inline; filename=\"" + filename + "\"");
        }

        return builder.body(resource);
    }

    private MediaType resolveMediaType(String contentType) {
        if (contentType == null || contentType.isBlank()) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }

        try {
            return MediaType.parseMediaType(contentType);
        } catch (Exception ignored) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }
}
