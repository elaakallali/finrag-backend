package com.talan.finrag.service.impl;

import com.talan.finrag.dto.DocumentChunkDto;
import com.talan.finrag.dto.IngestionJobStartResponseDto;
import com.talan.finrag.dto.IngestionProgressResponseDto;
import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.model.Chunk;
import com.talan.finrag.service.IAsyncIngestionService;
import com.talan.finrag.service.IChunkStorageService;
import com.talan.finrag.service.IDynamicChunkingFactory;
import com.talan.finrag.service.IIngestionHistoryService;
import com.talan.finrag.service.IngestionProgressSocketService;
import com.talan.finrag.service.IStoredDocumentService;
import com.talan.finrag.util.PageMetadataResolver;
import com.talan.finrag.util.PageRange;
import com.talan.finrag.util.SectionBlock;
import com.talan.finrag.util.SectionSplitter;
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
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

@Slf4j
@Service
@RequiredArgsConstructor
public class AsyncIngestionService implements IAsyncIngestionService {

    private final ParsingService parsingService;
    private final ChunkingStrategyFactory chunkingStrategyFactory;
    private final IDynamicChunkingFactory dynamicChunkingFactory;
    private final TokenChunkingAdjuster tokenChunkingAdjuster;
    private final IChunkStorageService chunkStorageService;
    private final IIngestionHistoryService ingestionHistoryService;
    private final IStoredDocumentService storedDocumentService;
    private final IngestionProgressSocketService ingestionProgressSocketService;
    private final SectionSplitter sectionSplitter;
    private final PageMetadataResolver pageMetadataResolver;

    private final ConcurrentMap<String, JobState> jobs = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, Future<?>> jobFutures = new ConcurrentHashMap<>();
    private final ExecutorService executorService = Executors.newCachedThreadPool();

    @Override
    public IngestionJobStartResponseDto startReportIngestion(
            MultipartFile file,
            String strategy,
            Integer maxTokens,
            Integer overlapTokens
    ) throws IOException {
        InMemoryMultipartFile snapshot = snapshot(file);
        String jobId = UUID.randomUUID().toString();
        String documentName = resolveDocumentName(file);

        jobs.put(jobId, JobState.queued(jobId, documentName));
        publishCurrentState(jobId);
        Future<?> future = executorService.submit(() -> runClassicJob(jobId, snapshot, strategy, maxTokens, overlapTokens, DocumentType.REPORT));
        jobFutures.put(jobId, future);

        return new IngestionJobStartResponseDto(jobId, "QUEUED");
    }

    @Override
    public IngestionJobStartResponseDto startReportDynamicIngestion(
            MultipartFile file,
            String chunkingStrategy,
            Integer maxTokens,
            Integer overlapTokens
    ) throws IOException {
        InMemoryMultipartFile snapshot = snapshot(file);
        String jobId = UUID.randomUUID().toString();
        String documentName = resolveDocumentName(file);

        jobs.put(jobId, JobState.queued(jobId, documentName));
        publishCurrentState(jobId);
        Future<?> future = executorService.submit(() -> runDynamicJob(jobId, snapshot, chunkingStrategy, maxTokens, overlapTokens, DocumentType.REPORT));
        jobFutures.put(jobId, future);

        return new IngestionJobStartResponseDto(jobId, "QUEUED");
    }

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
        publishCurrentState(jobId);
        Future<?> future = executorService.submit(() -> runClassicJob(jobId, snapshot, strategy, maxTokens, overlapTokens, DocumentType.REGULATION));
        jobFutures.put(jobId, future);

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
        publishCurrentState(jobId);
        Future<?> future = executorService.submit(() -> runDynamicJob(jobId, snapshot, chunkingStrategy, maxTokens, overlapTokens, DocumentType.REGULATION));
        jobFutures.put(jobId, future);

        return new IngestionJobStartResponseDto(jobId, "QUEUED");
    }

    @Override
    public Optional<IngestionProgressResponseDto> getProgress(String jobId) {
        JobState state = jobs.get(jobId);
        return state == null ? Optional.empty() : Optional.of(state.toDto());
    }

    @Override
    public boolean cancelJob(String jobId) {
        JobState state = jobs.get(jobId);
        if (state == null || state.isTerminal()) {
            return false;
        }

        state.cancelRequested = true;
        Future<?> future = jobFutures.get(jobId);
        if (future != null) {
            future.cancel(true);
        }

        finish(jobId, false, "CANCELLED", state.chunkCount, System.currentTimeMillis(), "Ingestion cancelled by user.");
        return true;
    }

    @PreDestroy
    void shutdownExecutor() {
        jobFutures.values().forEach(future -> future.cancel(true));
        executorService.shutdownNow();
    }

    private void runClassicJob(
            String jobId,
            MultipartFile file,
            String strategy,
            Integer maxTokens,
            Integer overlapTokens,
            DocumentType documentType
    ) {
        long startedAt = System.currentTimeMillis();
        String document = resolveDocumentName(file);
        String ingestionKey = UUID.randomUUID().toString();

        try {
            update(jobId, "RUNNING", "PARSING", null, null, null);
            var storedDocumentInfo = storedDocumentService.store(file, documentType);
            String markdown = parsingService.extractText(file);
            throwIfCancelled(jobId, documentType, ingestionKey);

            update(jobId, "RUNNING", "CHUNKING", null, null, null);
            List<String> sections = chunkingStrategyFactory.getStrategy(strategy).chunkDocument(markdown);
            List<Chunk> chunks = tokenChunkingAdjuster.applyClassic(buildClassicChunks(sections, markdown, document), maxTokens, overlapTokens);
            throwIfCancelled(jobId, documentType, ingestionKey);

            update(jobId, "RUNNING", "EMBEDDING", chunks.size(), null, null);
            List<Chunk> stored = chunkStorageService.store(
                    chunks,
                    document,
                    documentType,
                    buildStorageMetadata("classic", strategy, maxTokens, overlapTokens, ingestionKey)
            );
            throwIfCancelled(jobId, documentType, ingestionKey);

            update(jobId, "RUNNING", "STORING", stored.size(), null, null);
            ingestionHistoryService.record(
                    document,
                    documentType,
                    stored.size(),
                    strategy,
                    maxTokens,
                    overlapTokens,
                    false,
                    ingestionKey,
                    storedDocumentInfo.path().toString(),
                    storedDocumentInfo.contentType()
            );

            long durationMs = System.currentTimeMillis() - startedAt;
            finish(jobId, true, "DONE", stored.size(), durationMs, null);
            log.info("Async classic {} ingestion completed for {} with job {}", documentType.getValue(), document, jobId);
        } catch (CancellationException exception) {
            cleanupCancelledStore(documentType, ingestionKey);
            finish(jobId, false, "CANCELLED", null, System.currentTimeMillis() - startedAt, "Ingestion cancelled by user.");
            log.info("Async classic {} ingestion cancelled for {} with job {}", documentType.getValue(), document, jobId);
        } catch (Exception e) {
            long durationMs = System.currentTimeMillis() - startedAt;
            finish(jobId, false, "FAILED", null, durationMs, e.getMessage());
            log.error("Async classic {} ingestion failed for {} with job {}", documentType.getValue(), document, jobId, e);
        } finally {
            jobFutures.remove(jobId);
        }
    }

    private void runDynamicJob(
            String jobId,
            MultipartFile file,
            String chunkingStrategy,
            Integer maxTokens,
            Integer overlapTokens,
            DocumentType documentType
    ) {
        long startedAt = System.currentTimeMillis();
        String document = resolveDocumentName(file);
        String ingestionKey = UUID.randomUUID().toString();

        try {
            update(jobId, "RUNNING", "PARSING", null, null, null);
            var storedDocumentInfo = storedDocumentService.store(file, documentType);
            String markdown = parsingService.extractText(file);
            throwIfCancelled(jobId, documentType, ingestionKey);

            update(jobId, "RUNNING", "CHUNKING", null, null, null);
            List<DocumentChunkDto> chunkDtos = dynamicChunkingFactory.chunk(markdown, document, chunkingStrategy, maxTokens, overlapTokens);
            List<Chunk> chunks = buildDynamicChunks(chunkDtos);
            throwIfCancelled(jobId, documentType, ingestionKey);

            update(jobId, "RUNNING", "EMBEDDING", chunks.size(), null, null);
            List<Chunk> stored = chunkStorageService.store(
                    chunks,
                    document,
                    documentType,
                    buildStorageMetadata("dynamic", chunkingStrategy, maxTokens, overlapTokens, ingestionKey)
            );
            throwIfCancelled(jobId, documentType, ingestionKey);

            update(jobId, "RUNNING", "STORING", stored.size(), null, null);
            ingestionHistoryService.record(
                    document,
                    documentType,
                    stored.size(),
                    chunkingStrategy,
                    maxTokens,
                    overlapTokens,
                    true,
                    ingestionKey,
                    storedDocumentInfo.path().toString(),
                    storedDocumentInfo.contentType()
            );

            long durationMs = System.currentTimeMillis() - startedAt;
            finish(jobId, true, "DONE", stored.size(), durationMs, null);
            log.info("Async dynamic {} ingestion completed for {} with job {}", documentType.getValue(), document, jobId);
        } catch (CancellationException exception) {
            cleanupCancelledStore(documentType, ingestionKey);
            finish(jobId, false, "CANCELLED", null, System.currentTimeMillis() - startedAt, "Ingestion cancelled by user.");
            log.info("Async dynamic {} ingestion cancelled for {} with job {}", documentType.getValue(), document, jobId);
        } catch (Exception e) {
            long durationMs = System.currentTimeMillis() - startedAt;
            finish(jobId, false, "FAILED", null, durationMs, e.getMessage());
            log.error("Async dynamic {} ingestion failed for {} with job {}", documentType.getValue(), document, jobId, e);
        } finally {
            jobFutures.remove(jobId);
        }
    }

    private void throwIfCancelled(String jobId, DocumentType documentType, String ingestionKey) {
        JobState state = jobs.get(jobId);
        if (Thread.currentThread().isInterrupted() || (state != null && state.cancelRequested)) {
            cleanupCancelledStore(documentType, ingestionKey);
            throw new CancellationException("Ingestion cancelled");
        }
    }

    private void cleanupCancelledStore(DocumentType documentType, String ingestionKey) {
        chunkStorageService.deleteByIngestionKey(documentType, ingestionKey);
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
        publishCurrentState(jobId);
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
        publishCurrentState(jobId);
    }

    private void publishCurrentState(String jobId) {
        JobState state = jobs.get(jobId);
        if (state != null) {
            ingestionProgressSocketService.publish(jobId, state.toDto());
        }
    }

    private List<Chunk> buildClassicChunks(List<String> sections, String markdown, String sourceName) {
        List<Chunk> result = new ArrayList<>();
        List<SectionBlock> sectionBlocks = resolveSectionBlocks(markdown);
        int preferredIndex = 0;

        for (int i = 0; i < sections.size(); i++) {
            String section = sections.get(i);
            String title = section
                    .split("\n")[0]
                    .replace("##", "")
                    .trim();
            String sectionBody = extractSectionBody(section);
            SectionMatch match = findMatchingSectionBlock(sectionBlocks, title, sectionBody, preferredIndex);
            if (match != null) {
                preferredIndex = match.index();
            }

            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put("sourceName", sourceName);
            metadata.put("sectionTitle", match != null ? match.block().title() : title);
            metadata.put("pageStart", match != null ? match.block().pageStart() : null);
            metadata.put("pageEnd", match != null ? match.block().pageEnd() : null);

            result.add(new Chunk(i, title, section, metadata));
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

            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put("chunkId", chunkDto.getChunkId());
            metadata.put("sourceName", chunkDto.getSourceName());
            metadata.put("sectionTitle", chunkDto.getSectionTitle());
            metadata.put("chunkType", chunkDto.getChunkType());
            metadata.put("pageStart", chunkDto.getPageStart());
            metadata.put("pageEnd", chunkDto.getPageEnd());

            result.add(new Chunk(i, title, chunkDto.getContent(), metadata));
        }

        return result;
    }

    private List<SectionBlock> resolveSectionBlocks(String markdown) {
        Map<String, List<PageRange>> inferredPageRanges = pageMetadataResolver.loadSectionPageRangesFromPages();
        return sectionSplitter.splitIntoSections(markdown, inferredPageRanges);
    }

    private SectionMatch findMatchingSectionBlock(
            List<SectionBlock> sectionBlocks,
            String title,
            String sectionBody,
            int preferredIndex
    ) {
        if (sectionBlocks.isEmpty()) {
            return null;
        }

        String normalizedBody = normalizeForMatch(sectionBody);
        String normalizedTitle = normalizeForMatch(title);

        for (int offset = 0; offset < sectionBlocks.size(); offset++) {
            int index = (preferredIndex + offset) % sectionBlocks.size();
            SectionBlock candidate = sectionBlocks.get(index);
            String candidateBody = normalizeForMatch(candidate.content());

            if (!normalizedBody.isBlank() && candidateBody.contains(normalizedBody)) {
                return new SectionMatch(index, candidate);
            }
        }

        if (normalizedTitle.isBlank()) {
            return null;
        }

        for (int offset = 0; offset < sectionBlocks.size(); offset++) {
            int index = (preferredIndex + offset) % sectionBlocks.size();
            SectionBlock candidate = sectionBlocks.get(index);
            if (normalizeForMatch(candidate.title()).equals(normalizedTitle)) {
                return new SectionMatch(index, candidate);
            }
        }

        return null;
    }

    private String extractSectionBody(String section) {
        String normalized = section == null ? "" : section.replace("\r\n", "\n").replace('\r', '\n');
        int firstLineBreak = normalized.indexOf('\n');

        if (normalized.startsWith("## ") && firstLineBreak >= 0) {
            return normalized.substring(firstLineBreak + 1).trim();
        }

        return normalized.trim();
    }

    private String normalizeForMatch(String value) {
        if (value == null) {
            return "";
        }

        return value
                .replace("\r\n", "\n")
                .replace('\r', '\n')
                .replaceAll("\\s+", " ")
                .trim();
    }

    private Map<String, Object> buildStorageMetadata(
            String mode,
            String strategy,
            Integer maxTokens,
            Integer overlapTokens,
            String ingestionKey
    ) {
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("mode", mode);
        metadata.put("strategy", strategy);
        metadata.put("ingestionKey", ingestionKey);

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
        private volatile boolean cancelRequested;

        private JobState(String jobId, String documentName, String status, String stage) {
            this.jobId = jobId;
            this.documentName = documentName;
            this.status = status;
            this.stage = stage;
        }

        static JobState queued(String jobId, String documentName) {
            return new JobState(jobId, documentName, "QUEUED", "QUEUED");
        }

        boolean isTerminal() {
            return "DONE".equals(status) || "FAILED".equals(status) || "CANCELLED".equals(status);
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

    private record SectionMatch(int index, SectionBlock block) {
    }
}
