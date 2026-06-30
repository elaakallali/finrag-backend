package com.talan.finrag.service.impl;

import com.talan.finrag.config.BenchmarkProperties;
import com.talan.finrag.dto.BenchmarkCombinationResult;
import com.talan.finrag.dto.BenchmarkReport;
import com.talan.finrag.dto.BenchmarkRunRequest;
import com.talan.finrag.dto.ChunkingConfig;
import com.talan.finrag.dto.FinancialTestCase;
import com.talan.finrag.model.Chunk;
import com.talan.finrag.service.IBenchmarkService;
import com.talan.finrag.service.IChunkStorageService;
import com.talan.finrag.service.IChunkingService;
import com.talan.finrag.service.IParsingService;
import com.talan.finrag.service.IQuestionSetLoader;
import com.talan.finrag.util.ChunkAssembler;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
public class BenchmarkService implements IBenchmarkService {

    private final IParsingService parsingService;
    private final ChunkingStrategyFactory chunkingStrategyFactory;
    private final ChunkAssembler chunkAssembler;
    private final IChunkStorageService chunkStorageService;
    private final BenchmarkScoringService scoringService;
    private final IQuestionSetLoader questionSetLoader;
    private final BenchmarkReportExporter reportExporter;
    private final BenchmarkProperties properties;
    private final VectorStore benchmarkVectorStore;

    public BenchmarkService(
            IParsingService parsingService,
            ChunkingStrategyFactory chunkingStrategyFactory,
            ChunkAssembler chunkAssembler,
            IChunkStorageService chunkStorageService,
            BenchmarkScoringService scoringService,
            IQuestionSetLoader questionSetLoader,
            BenchmarkReportExporter reportExporter,
            BenchmarkProperties properties,
            @Qualifier("benchmarkVectorStore") VectorStore benchmarkVectorStore
    ) {
        this.parsingService = parsingService;
        this.chunkingStrategyFactory = chunkingStrategyFactory;
        this.chunkAssembler = chunkAssembler;
        this.chunkStorageService = chunkStorageService;
        this.scoringService = scoringService;
        this.questionSetLoader = questionSetLoader;
        this.reportExporter = reportExporter;
        this.properties = properties;
        this.benchmarkVectorStore = benchmarkVectorStore;
    }

    @Override
    public BenchmarkReport run(MultipartFile file, MultipartFile questionsFile, BenchmarkRunRequest request) throws Exception {
        String runId = UUID.randomUUID().toString();
        String documentName = resolveDocumentName(file);
        Instant startedAt = Instant.now();

        log.info("Benchmark {} démarré pour {}", runId, documentName);
        String markdown = parsingService.extractText(file);

        List<String> strategyNames = resolveOrDefault(request.strategies(), properties.defaultStrategies());
        List<Integer> chunkSizesTokens = resolveOrDefault(request.chunkSizesTokens(), properties.defaultChunkSizesTokens());
        double overlapRatio = request.overlapRatio() != null ? request.overlapRatio() : properties.defaultOverlapRatio();
        int topK = request.topK() != null ? request.topK() : properties.defaultTopK();

        List<FinancialTestCase> testCases;
        try (var questionsStream = questionsFile.getInputStream()) {
            testCases = questionSetLoader.load(questionsStream);
        }
        List<BenchmarkCombinationResult> results = new ArrayList<>();

        for (String strategyName : strategyNames) {
            IChunkingService strategy = chunkingStrategyFactory.getStrategy(strategyName);

            for (int chunkSizeTokens : chunkSizesTokens) {
                results.add(runCombination(
                        runId, documentName, markdown, strategy, strategyName,
                        chunkSizeTokens, overlapRatio, topK, testCases
                ));
            }
        }

        BenchmarkCombinationResult best = results.stream()
                .max(Comparator.comparingDouble(BenchmarkCombinationResult::hitRate))
                .orElse(null);

        BenchmarkReport report = new BenchmarkReport(runId, documentName, startedAt, Instant.now(), results, best);
        reportExporter.export(report);

        log.info("Benchmark {} terminé — {} combinaisons évaluées, meilleure : {}",
                runId, results.size(), best != null ? best.strategy() + "/" + best.chunkSizeTokens() : "n/a");

        return report;
    }

    private BenchmarkCombinationResult runCombination(
            String runId, String documentName, String markdown,
            IChunkingService strategy, String strategyName,
            int chunkSizeTokens, double overlapRatio, int topK,
            List<FinancialTestCase> testCases
    ) {
        ChunkingConfig config = new ChunkingConfig(chunkSizeTokens, overlapRatio);

        long chunkingStart = System.currentTimeMillis();
        List<String> sections = strategy.chunkDocument(markdown, config);
        long chunkingDurationMs = System.currentTimeMillis() - chunkingStart;

        List<Chunk> chunks = chunkAssembler.fromSections(sections);

        Map<String, Object> tags = Map.of(
                "runId", runId,
                "strategy", strategyName,
                "chunkSizeTokens", chunkSizeTokens,
                "overlapRatio", overlapRatio
        );

        long indexingStart = System.currentTimeMillis();
        chunkStorageService.store(chunks, benchmarkVectorStore, documentName, tags);
        long indexingDurationMs = System.currentTimeMillis() - indexingStart;

        log.info("Combinaison {}/{} tokens : {} chunks, chunking={}ms, indexation={}ms",
                strategyName, chunkSizeTokens, chunks.size(), chunkingDurationMs, indexingDurationMs);

        return scoringService.evaluate(
                benchmarkVectorStore, runId, strategyName, chunkSizeTokens, overlapRatio, topK,
                testCases, chunks.size(), chunkingDurationMs, indexingDurationMs
        );
    }

    private <T> List<T> resolveOrDefault(List<T> provided, List<T> defaults) {
        return (provided == null || provided.isEmpty()) ? defaults : provided;
    }

    private String resolveDocumentName(MultipartFile file) {
        String filename = file.getOriginalFilename();
        return filename != null && !filename.isBlank() ? filename : "unknown.pdf";
    }
}
