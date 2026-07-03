package com.talan.finrag.service.impl;

import com.talan.finrag.dto.DocumentChunkDto;
import com.talan.finrag.dto.IngestionJobStartResponseDto;
import com.talan.finrag.dto.IngestionProgressResponseDto;
import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.model.Chunk;
import com.talan.finrag.service.IAsyncIngestionService;
import com.talan.finrag.service.IChunkStorageService;
import com.talan.finrag.service.IIngestionHistoryService;
import com.talan.finrag.util.TokenChunkingAdjuster;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Slf4j
@Service
@RequiredArgsConstructor
public class AsyncIngestionService implements IAsyncIngestionService {

    private final ParsingService parsingService;
    private final ChunkingStrategyFactory chunkingStrategyFactory;
    private final DynamicChunkingFactory dynamicChunkingFactory;
    private final TokenChunkingAdjuster tokenChunkingAdjuster;
    private final IChunkStorageService chunkStorageService;
    private final IIngestionHistoryService ingestionHistoryService;

    private final ConcurrentMap<String, JobState> jobs = new ConcurrentHashMap<>();
    private final ExecutorService executorService = Executors.newCachedThreadPool();

    @Override
    public IngestionJobStartResponseDto startRegulationIngestion(
            MultipartFile file,
            String strategy,
            Integer maxTokens,
            Integer overlapTokens
    ) throws IOException {
        InMemoryMultipartFile snapshot = snapshot(file);
        String jobId = UUID.randomUUID().toString();
        String documentName = resolveDocumentName(file);

        jobs.put(jobId, JobState.queued(jobId, documentName));
        executorService.submit(() -> runClassicRegulationJob(jobId, snapshot, strategy, maxTokens, overlapTokens));

        return new IngestionJobStartResponseDto(jobId, "QUEUED");
    }

    @Override
    public IngestionJobStartResponseDto startRegulationDynamicIngestion(
            MultipartFile file,
            String chunkingStrategy,
            Integer maxTokens,
            Integer overlapTokens
    ) throws IOException {
        InMemoryMultipartFile snapshot = snapshot(file);
        String jobId = UUID.randomUUID().toString();
        String documentName = resolveDocumentName(file);

        jobs.put(jobId, JobState.queued(jobId, documentName));
        executorService.submit(() -> runDynamicRegulationJob(jobId, snapshot, chunkingStrategy, maxTokens, overlapTokens));

        return new IngestionJobStartResponseDto(jobId, "QUEUED");
    }

    @Override
    public Optional<IngestionProgressResponseDto> getProgress(String jobId) {
        JobState state = jobs.get(jobId);
        return state == null ? Optional.empty() : Optional.of(state.toDto());
    }

    @PreDestroy
    void shutdownExecutor() {
        executorService.shutdownNow();
    }

    private void runClassicRegulationJob(
            String jobId,
            MultipartFile file,
            String strategy,
            Integer maxTokens,
            Integer overlapTokens
    ) {
        long startedAt = System.currentTimeMillis();
        String document = resolveDocumentName(file);

        try {
            update(jobId, "RUNNING", "PARSING", null, null, null);
            String markdown = parsingService.extractText(file);

            update(jobId, "RUNNING", "CHUNKING", null, null, null);
            List<String> sections = chunkingStrategyFactory.getStrategy(strategy).chunkDocument(markdown);
            List<Chunk> chunks = tokenChunkingAdjuster.applyClassic(buildClassicChunks(sections), maxTokens, overlapTokens);

            update(jobId, "RUNNING", "EMBEDDING", chunks.size(), null, null);
            List<Chunk> stored = chunkStorageService.store(
                    chunks,
                    document,
                    DocumentType.REGULATION,
                    buildStorageMetadata("classic", strategy, maxTokens, overlapTokens)
            );

            update(jobId, "RUNNING", "STORING", stored.size(), null, null);
            ingestionHistoryService.record(
                    document,
                    DocumentType.REGULATION,
                    stored.size(),
                    strategy,
                    maxTokens,
                    overlapTokens,
                    false
            );

            long durationMs = System.currentTimeMillis() - startedAt;
            finish(jobId, true, "DONE", stored.size(), durationMs, null);
            log.info("Async classic regulation ingestion completed for {} with job {}", document, jobId);
        } catch (Exception e) {
            long durationMs = System.currentTimeMillis() - startedAt;
            finish(jobId, false, "FAILED", null, durationMs, e.getMessage());
            log.error("Async classic regulation ingestion failed for {} with job {}", document, jobId, e);
        }
    }

    private void runDynamicRegulationJob(
            String jobId,
            MultipartFile file,
            String chunkingStrategy,
            Integer maxTokens,
            Integer overlapTokens
    ) {
        long startedAt = System.currentTimeMillis();
        String document = resolveDocumentName(file);

        try {
            update(jobId, "RUNNING", "PARSING", null, null, null);
            String markdown = parsingService.extractText(file);

            update(jobId, "RUNNING", "CHUNKING", null, null, null);
            List<DocumentChunkDto> chunkDtos = dynamicChunkingFactory.chunk(markdown, document, chunkingStrategy, maxTokens, overlapTokens);
            List<Chunk> chunks = buildDynamicChunks(chunkDtos);

            update(jobId, "RUNNING", "EMBEDDING", chunks.size(), null, null);
            List<Chunk> stored = chunkStorageService.store(
                    chunks,
                    document,
                    DocumentType.REGULATION,
                    buildStorageMetadata("dynamic", chunkingStrategy, maxTokens, overlapTokens)
            );

            update(jobId, "RUNNING", "STORING", stored.size(), null, null);
            ingestionHistoryService.record(
                    document,
                    DocumentType.REGULATION,
                    stored.size(),
                    chunkingStrategy,
                    maxTokens,
                    overlapTokens,
                    true
            );

            long durationMs = System.currentTimeMillis() - startedAt;
            finish(jobId, true, "DONE", stored.size(), durationMs, null);
            log.info("Async dynamic regulation ingestion completed for {} with job {}", document, jobId);
        } catch (Exception e) {
            long durationMs = System.currentTimeMillis() - startedAt;
            finish(jobId, false, "FAILED", null, durationMs, e.getMessage());
            log.error("Async dynamic regulation ingestion failed for {} with job {}", document, jobId, e);
        }
    }

    private void update(
            String jobId,
            String status,
            String stage,
            Integer chunkCount,
            Long timestamp,
            String error
    ) {
        jobs.computeIfPresent(jobId, (ignored, state) -> state.update(status, stage, chunkCount, timestamp, error));
    }

    private void finish(
            String jobId,
            boolean success,
            String status,
            Integer chunkCount,
            long timestamp,
            String error
    ) {
        jobs.computeIfPresent(jobId, (ignored, state) -> state.finish(success, status, chunkCount, timestamp, error));
    }

    private List<Chunk> buildClassicChunks(List<String> sections) {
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

    private List<Chunk> buildDynamicChunks(List<DocumentChunkDto> chunkDtos) {
        List<Chunk> result = new ArrayList<>();

        for (int i = 0; i < chunkDtos.size(); i++) {
            DocumentChunkDto chunkDto = chunkDtos.get(i);
            String title = chunkDto.getSectionTitle() != null && !chunkDto.getSectionTitle().isBlank()
                    ? chunkDto.getSectionTitle()
                    : "Chunk " + (i + 1);

            result.add(new Chunk(i, title, chunkDto.getContent()));
        }

        return result;
    }

    private Map<String, Object> buildStorageMetadata(
            String mode,
            String strategy,
            Integer maxTokens,
            Integer overlapTokens
    ) {
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("mode", mode);
        metadata.put("strategy", strategy);

        if (maxTokens != null) {
            metadata.put("maxTokens", maxTokens);
        }

        if (overlapTokens != null) {
            metadata.put("overlapTokens", overlapTokens);
        }

        return metadata;
    }

    private String resolveDocumentName(MultipartFile file) {
        String filename = file.getOriginalFilename();
        return filename != null && !filename.isBlank() ? filename : "unknown.pdf";
    }

    private InMemoryMultipartFile snapshot(MultipartFile file) throws IOException {
        return new InMemoryMultipartFile(
                file.getName(),
                file.getOriginalFilename(),
                file.getContentType(),
                file.getBytes()
        );
    }

    private static final class JobState {
        private final String jobId;
        private final String documentName;
        private volatile String status;
        private volatile String stage;
        private volatile Boolean success;
        private volatile Long timestamp;
        private volatile String error;
        private volatile Integer chunkCount;

        private JobState(String jobId, String documentName, String status, String stage) {
            this.jobId = jobId;
            this.documentName = documentName;
            this.status = status;
            this.stage = stage;
        }

        static JobState queued(String jobId, String documentName) {
            return new JobState(jobId, documentName, "QUEUED", "QUEUED");
        }

        JobState update(
                String status,
                String stage,
                Integer chunkCount,
                Long timestamp,
                String error
        ) {
            this.status = status;
            this.stage = stage;
            if (chunkCount != null) {
                this.chunkCount = chunkCount;
            }
            if (timestamp != null) {
                this.timestamp = timestamp;
            }
            if (error != null) {
                this.error = error;
            }
            return this;
        }

        JobState finish(
                boolean success,
                String status,
                Integer chunkCount,
                Long timestamp,
                String error
        ) {
            this.success = success;
            this.status = status;
            this.stage = status;
            this.chunkCount = chunkCount;
            this.timestamp = timestamp;
            this.error = error;
            return this;
        }

        IngestionProgressResponseDto toDto() {
            return new IngestionProgressResponseDto(
                    jobId,
                    status,
                    stage,
                    documentName,
                    success,
                    timestamp,
                    error,
                    chunkCount
            );
        }
    }

    private static final class InMemoryMultipartFile implements MultipartFile {
        private final String name;
        private final String originalFilename;
        private final String contentType;
        private final byte[] content;

        private InMemoryMultipartFile(String name, String originalFilename, String contentType, byte[] content) {
            this.name = name;
            this.originalFilename = originalFilename;
            this.contentType = contentType;
            this.content = content;
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public String getOriginalFilename() {
            return originalFilename;
        }

        @Override
        public String getContentType() {
            return contentType;
        }

        @Override
        public boolean isEmpty() {
            return content.length == 0;
        }

        @Override
        public long getSize() {
            return content.length;
        }

        @Override
        public byte[] getBytes() {
            return content.clone();
        }

        @Override
        public InputStream getInputStream() {
            return new ByteArrayInputStream(content);
        }

        @Override
        public void transferTo(java.io.File dest) throws IOException, IllegalStateException {
            org.springframework.util.FileCopyUtils.copy(content, dest);
        }
    }
}
