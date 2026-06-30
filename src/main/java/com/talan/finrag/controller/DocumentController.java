package com.talan.finrag.controller;

import com.talan.finrag.dto.DocumentChunkDto;
import com.talan.finrag.dto.IngestionResponseDto;
import com.talan.finrag.model.Chunk;
import com.talan.finrag.service.IChunkingService;
import com.talan.finrag.service.IDocumentService;
import com.talan.finrag.service.IDynamicChunkingFactory;
import com.talan.finrag.service.IParsingService;
import com.talan.finrag.service.impl.ChunkingStrategyFactory;
import com.talan.finrag.service.impl.ParsingService;
import com.talan.finrag.util.TokenChunkingAdjuster;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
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
            @RequestParam(defaultValue = "MIXED") String strategy,
            @RequestParam(required = false) Integer maxTokens,
            @RequestParam(required = false, defaultValue = "0") Integer overlapTokens
    ) {
        long start = System.currentTimeMillis();
        try {
            documentService.ingestReport(file, strategy, maxTokens, overlapTokens);
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(IngestionResponseDto.ok(System.currentTimeMillis() - start));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(IngestionResponseDto.fail(System.currentTimeMillis() - start, e.getMessage()));
        }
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
            documentService.ingestReportDynamic(file, chunkingStrategy, maxTokens, overlapTokens);
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(IngestionResponseDto.ok(System.currentTimeMillis() - start));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(IngestionResponseDto.fail(System.currentTimeMillis() - start, e.getMessage()));
        }
    }

    @PostMapping("/regulation/ingest")
    public ResponseEntity<IngestionResponseDto> ingestRegulation(
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "MIXED") String strategy,
            @RequestParam(required = false) Integer maxTokens,
            @RequestParam(required = false, defaultValue = "0") Integer overlapTokens
    ) {
        long start = System.currentTimeMillis();
        try {
            documentService.ingestRegulation(file, strategy, maxTokens, overlapTokens);
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(IngestionResponseDto.ok(System.currentTimeMillis() - start));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(IngestionResponseDto.fail(System.currentTimeMillis() - start, e.getMessage()));
        }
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
            documentService.ingestRegulationDynamic(file, chunkingStrategy, maxTokens, overlapTokens);
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(IngestionResponseDto.ok(System.currentTimeMillis() - start));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(IngestionResponseDto.fail(System.currentTimeMillis() - start, e.getMessage()));
        }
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
