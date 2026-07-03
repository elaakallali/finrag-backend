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
import com.talan.finrag.service.IChunkingService;
import com.talan.finrag.service.IDocumentService;
import com.talan.finrag.service.IDynamicChunkingFactory;
import com.talan.finrag.service.IIngestionHistoryService;
import com.talan.finrag.service.IParsingService;
import com.talan.finrag.service.impl.ChunkingStrategyFactory;
import com.talan.finrag.service.impl.ParsingService;
import com.talan.finrag.util.TokenChunkingAdjuster;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;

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

    @PostMapping("/upload")
    public ResponseEntity<List<Chunk>> uploadDocument(
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "MIXED") String strategy,
            @RequestParam(required = false) Integer maxTokens,
            @RequestParam(required = false, defaultValue = "0") Integer overlapTokens
    ) throws Exception {
        String markdown = parsingService.extractText(file);
        IChunkingService chunkingService = chunkingStrategyFactory.getStrategy(strategy);
        List<String> sections = chunkingService.chunkDocument(markdown);
        return ResponseEntity.ok(tokenChunkingAdjuster.applyClassic(buildChunks(sections), maxTokens, overlapTokens));
    }

    @PostMapping("/upload/chunks")
    public ResponseEntity<List<Chunk>> uploadDocumentChunks(
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "MIXED") String strategy,
            @RequestParam(required = false) Integer maxTokens,
            @RequestParam(required = false, defaultValue = "0") Integer overlapTokens
    ) throws Exception {
        String markdown = parsingService.extractText(file);
        IChunkingService chunkingService = chunkingStrategyFactory.getStrategy(strategy);
        List<String> sections = chunkingService.chunkDocument(markdown);
        return ResponseEntity.ok(tokenChunkingAdjuster.applyClassic(buildChunks(sections), maxTokens, overlapTokens));
    }

    @PostMapping("/report/ingest")
    public ResponseEntity<IngestionResponseDto> ingestReport(
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "SEMANTIC") String strategy,
            @RequestParam(required = false) Integer maxTokens,
            @RequestParam(required = false, defaultValue = "0") Integer overlapTokens
    ) {
        long start = System.currentTimeMillis();
        try {
            DocumentUploadResponseDto result = documentService.ingestReport(file, strategy, maxTokens, overlapTokens);
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(IngestionResponseDto.ok(System.currentTimeMillis() - start, result.totalChunks()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(IngestionResponseDto.fail(System.currentTimeMillis() - start, e.getMessage()));
        }
    }

    @PostMapping("/report/ingest/details")
    public ResponseEntity<DocumentUploadResponseDto> ingestReportDetails(
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "SEMANTIC") String strategy,
            @RequestParam(required = false) Integer maxTokens,
            @RequestParam(required = false, defaultValue = "0") Integer overlapTokens
    ) throws Exception {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(documentService.ingestReport(file, strategy, maxTokens, overlapTokens));
    }

    @PostMapping("/report/ingest/dynamic")
    public ResponseEntity<IngestionResponseDto> ingestReportDynamic(
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "markdown") String chunkingStrategy,
            @RequestParam(required = false) Integer maxTokens,
            @RequestParam(required = false, defaultValue = "0") Integer overlapTokens
    ) {
        long start = System.currentTimeMillis();
        try {
            DocumentUploadResponseDto result = documentService.ingestReportDynamic(file, chunkingStrategy, maxTokens, overlapTokens);
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(IngestionResponseDto.ok(System.currentTimeMillis() - start, result.totalChunks()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(IngestionResponseDto.fail(System.currentTimeMillis() - start, e.getMessage()));
        }
    }

    @PostMapping("/report/ingest/dynamic/details")
    public ResponseEntity<DocumentUploadResponseDto> ingestReportDynamicDetails(
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "markdown") String chunkingStrategy,
            @RequestParam(required = false) Integer maxTokens,
            @RequestParam(required = false, defaultValue = "0") Integer overlapTokens
    ) throws Exception {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(documentService.ingestReportDynamic(file, chunkingStrategy, maxTokens, overlapTokens));
    }

    @PostMapping("/regulation/ingest")
    public ResponseEntity<IngestionResponseDto> ingestRegulation(
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "SEMANTIC") String strategy,
            @RequestParam(required = false) Integer maxTokens,
            @RequestParam(required = false, defaultValue = "0") Integer overlapTokens
    ) {
        long start = System.currentTimeMillis();
        try {
            DocumentUploadResponseDto result = documentService.ingestRegulation(file, strategy, maxTokens, overlapTokens);
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(IngestionResponseDto.ok(System.currentTimeMillis() - start, result.totalChunks()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(IngestionResponseDto.fail(System.currentTimeMillis() - start, e.getMessage()));
        }
    }

    @PostMapping("/regulation/ingest/details")
    public ResponseEntity<DocumentUploadResponseDto> ingestRegulationDetails(
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "SEMANTIC") String strategy,
            @RequestParam(required = false) Integer maxTokens,
            @RequestParam(required = false, defaultValue = "0") Integer overlapTokens
    ) throws Exception {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(documentService.ingestRegulation(file, strategy, maxTokens, overlapTokens));
    }

    @PostMapping("/regulation/ingest/dynamic")
    public ResponseEntity<IngestionResponseDto> ingestRegulationDynamic(
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "markdown") String chunkingStrategy,
            @RequestParam(required = false) Integer maxTokens,
            @RequestParam(required = false, defaultValue = "0") Integer overlapTokens
    ) {
        long start = System.currentTimeMillis();
        try {
            DocumentUploadResponseDto result = documentService.ingestRegulationDynamic(file, chunkingStrategy, maxTokens, overlapTokens);
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(IngestionResponseDto.ok(System.currentTimeMillis() - start, result.totalChunks()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(IngestionResponseDto.fail(System.currentTimeMillis() - start, e.getMessage()));
        }
    }

    @PostMapping("/regulation/ingest/async")
    public ResponseEntity<IngestionJobStartResponseDto> ingestRegulationAsync(
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "SEMANTIC") String strategy,
            @RequestParam(required = false) Integer maxTokens,
            @RequestParam(required = false, defaultValue = "0") Integer overlapTokens
    ) throws Exception {
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(asyncIngestionService.startRegulationIngestion(file, strategy, maxTokens, overlapTokens));
    }

    @PostMapping("/regulation/ingest/dynamic/async")
    public ResponseEntity<IngestionJobStartResponseDto> ingestRegulationDynamicAsync(
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "markdown") String chunkingStrategy,
            @RequestParam(required = false) Integer maxTokens,
            @RequestParam(required = false, defaultValue = "0") Integer overlapTokens
    ) throws Exception {
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(asyncIngestionService.startRegulationDynamicIngestion(file, chunkingStrategy, maxTokens, overlapTokens));
    }

    @GetMapping("/regulation/ingest/progress/{jobId}")
    public ResponseEntity<IngestionProgressResponseDto> getRegulationIngestionProgress(
            @PathVariable String jobId
    ) {
        return asyncIngestionService.getProgress(jobId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/regulation/ingest/dynamic/details")
    public ResponseEntity<DocumentUploadResponseDto> ingestRegulationDynamicDetails(
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "markdown") String chunkingStrategy,
            @RequestParam(required = false) Integer maxTokens,
            @RequestParam(required = false, defaultValue = "0") Integer overlapTokens
    ) throws Exception {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(documentService.ingestRegulationDynamic(file, chunkingStrategy, maxTokens, overlapTokens));
    }

    @GetMapping("/regulation/history")
    public ResponseEntity<List<IngestionHistoryDto>> getRegulationHistory() {
        return ResponseEntity.ok(ingestionHistoryService.getHistory(DocumentType.REGULATION));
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
            @RequestParam(defaultValue = "markdown") String chunkingStrategy,
            @RequestParam(required = false) Integer maxTokens,
            @RequestParam(required = false, defaultValue = "0") Integer overlapTokens
    ) throws Exception {
        String markdown = parsingServiceV2.extractText(file);
        return ResponseEntity.ok(dynamicChunkingFactory.chunk(markdown, file.getOriginalFilename(), chunkingStrategy, maxTokens, overlapTokens));
    }

    @PostMapping(
            value = "/report/benchmark",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ResponseEntity<BenchmarkResponseDto> benchmarkReport(
            @RequestParam("file") MultipartFile file,
            @RequestParam("questionsFile") MultipartFile questionsFile,
            @RequestParam("strategies") List<String> strategies,
            @RequestParam("chunkSizesTokens") List<Integer> chunkSizesTokens,
            @RequestParam(value = "overlapRatio", required = false) List<Double> overlapRatios,
            @RequestParam(defaultValue = "5") int topK,
            @RequestParam(defaultValue = "dynamic") String mode
    ) throws Exception {
        return ResponseEntity.ok(benchmarkService.benchmarkReport(
                file,
                questionsFile,
                strategies,
                chunkSizesTokens,
                overlapRatios,
                topK,
                mode
        ));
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
