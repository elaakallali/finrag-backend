package com.talan.finrag.service.impl;

import com.talan.finrag.dto.BenchmarkConfigResultDto;
import com.talan.finrag.dto.BenchmarkQuestionResultDto;
import com.talan.finrag.dto.BenchmarkRunResponseDto;
import com.talan.finrag.dto.SearchResultDto;
import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.model.BenchmarkTestCase;
import com.talan.finrag.model.Chunk;
import com.talan.finrag.service.IBenchmarkService;
import com.talan.finrag.service.IChunkStorageService;
import com.talan.finrag.service.ISimilaritySearchService;
import com.talan.finrag.util.AnswerMatcher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class BenchmarkService implements IBenchmarkService {

    private static final List<Integer> CHUNK_SIZES = List.of(300, 500, 800);
    private static final List<Double> OVERLAP_RATIOS = List.of(0.10, 0.15, 0.20);
    private static final int SEARCH_TOP_K = 5;

    private final ParsingService parsingService;
    private final ChunkingStrategyFactory chunkingStrategyFactory;
    private final ChunkingOrchestrator chunkingOrchestrator;
    private final IChunkStorageService chunkStorageService;
    private final ISimilaritySearchService similaritySearchService;
    private final TestCaseExcelParser testCaseExcelParser;

    @Override
    public BenchmarkRunResponseDto run(MultipartFile documentFile, MultipartFile questionsFile) throws Exception {
        String runId = UUID.randomUUID().toString();
        Instant startedAt = Instant.now();
        String documentName = resolveDocumentName(documentFile);

        log.info("Benchmark {} demarre pour {}", runId, documentName);

        List<BenchmarkTestCase> testCases = testCaseExcelParser.parse(questionsFile);
        if (testCases.isEmpty()) {
            throw new IllegalArgumentException("Aucun cas de test trouve dans le fichier Excel");
        }

        String markdown = parsingService.extractText(documentFile);
        chunkStorageService.clearTable(DocumentType.REPORT);

        List<BenchmarkConfigResultDto> results = new ArrayList<>();
        for (String strategy : chunkingStrategyFactory.getAllStrategyNames()) {
            for (int chunkSize : CHUNK_SIZES) {
                for (double overlapRatio : OVERLAP_RATIOS) {
                    int overlap = (int) Math.round(chunkSize * overlapRatio);
                    if (overlap <= 0 || overlap >= chunkSize) {
                        continue;
                    }

                    results.add(evaluateConfiguration(
                            markdown,
                            documentName,
                            strategy,
                            chunkSize,
                            overlapRatio,
                            overlap,
                            testCases
                    ));
                }
            }
        }

        BenchmarkConfigResultDto optimal = results.stream()
                .max(Comparator
                        .comparingDouble(BenchmarkConfigResultDto::hitRate)
                        .thenComparingInt(BenchmarkConfigResultDto::hits)
                        .thenComparingDouble(result -> -result.indexingDurationMs()))
                .orElse(null);

        Instant finishedAt = Instant.now();
        log.info("Benchmark {} termine ({} configurations)", runId, results.size());

        return new BenchmarkRunResponseDto(
                runId,
                documentName,
                startedAt,
                finishedAt,
                results,
                optimal
        );
    }

    private BenchmarkConfigResultDto evaluateConfiguration(
            String markdown,
            String documentName,
            String strategy,
            int chunkSize,
            double overlapRatio,
            int overlap,
            List<BenchmarkTestCase> testCases
    ) {
        String chunkConfig = chunkingOrchestrator.buildChunkConfig(strategy, chunkSize, overlap);
        log.info("Evaluation configuration {}", chunkConfig);

        long chunkingStart = System.currentTimeMillis();
        List<String> sections = chunkingOrchestrator.chunk(markdown, strategy, chunkSize, overlap);
        long chunkingDurationMs = System.currentTimeMillis() - chunkingStart;

        List<Chunk> chunks = buildChunks(sections);
        long indexingStart = System.currentTimeMillis();
        chunkStorageService.store(chunks, documentName, DocumentType.REPORT, chunkConfig, null, null);
        long indexingDurationMs = System.currentTimeMillis() - indexingStart;

        List<BenchmarkQuestionResultDto> questionResults = new ArrayList<>();
        Map<String, CategoryStats> categoryStats = new HashMap<>();
        int hits = 0;
        int scoredQuestionsCount = 0;

        for (BenchmarkTestCase testCase : testCases) {
            List<SearchResultDto> searchResults = similaritySearchService.search(
                    testCase.question(),
                    SEARCH_TOP_K,
                    DocumentType.REPORT,
                    chunkConfig,
                    null
            );

            Evaluation evaluation = evaluateQuestion(testCase, searchResults);
            questionResults.add(new BenchmarkQuestionResultDto(
                    testCase.id(),
                    testCase.category(),
                    testCase.question(),
                    testCase.expectedAnswer(),
                    evaluation.hit(),
                    evaluation.rank(),
                    evaluation.topScore(),
                    evaluation.retrievedSnippet()
            ));

            if (!testCase.isScorableForReports()) {
                continue;
            }

            scoredQuestionsCount++;
            CategoryStats stats = categoryStats.computeIfAbsent(
                    testCase.category(),
                    key -> new CategoryStats()
            );
            stats.total++;
            if (evaluation.hit()) {
                hits++;
                stats.hits++;
            }
        }

        double hitRate = scoredQuestionsCount == 0 ? 0.0 : (double) hits / scoredQuestionsCount;
        Map<String, Double> hitRateByCategory = new LinkedHashMap<>();
        categoryStats.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .forEach(entry -> hitRateByCategory.put(
                        entry.getKey(),
                        entry.getValue().hitRate()
                ));

        return new BenchmarkConfigResultDto(
                strategy,
                chunkSize,
                overlapRatio,
                chunkConfig,
                chunks.size(),
                chunkingDurationMs,
                indexingDurationMs,
                scoredQuestionsCount,
                hits,
                hitRate,
                hitRateByCategory,
                questionResults
        );
    }

    private Evaluation evaluateQuestion(BenchmarkTestCase testCase, List<SearchResultDto> searchResults) {
        if (searchResults.isEmpty()) {
            boolean hit = "out_of_scope".equalsIgnoreCase(testCase.expectedBehavior());
            return new Evaluation(hit, null, 0.0, null);
        }

        double topScore = searchResults.get(0).score() == null ? 0.0 : searchResults.get(0).score();
        for (int index = 0; index < searchResults.size(); index++) {
            SearchResultDto result = searchResults.get(index);
            String content = result.content() == null ? "" : result.content();
            if (AnswerMatcher.matches(
                    testCase.expectedAnswer(),
                    content,
                    testCase.expectedBehavior(),
                    topScore
            )) {
                return new Evaluation(
                        true,
                        index + 1,
                        topScore,
                        truncate(content)
                );
            }
        }

        return new Evaluation(
                false,
                null,
                topScore,
                truncate(searchResults.get(0).content())
        );
    }

    private List<Chunk> buildChunks(List<String> sections) {
        List<Chunk> result = new ArrayList<>();
        for (int index = 0; index < sections.size(); index++) {
            String section = sections.get(index);
            String title = section
                    .split("\n")[0]
                    .replace("##", "")
                    .trim();
            result.add(new Chunk(index, title, section));
        }
        return result;
    }

    private String resolveDocumentName(MultipartFile file) {
        String filename = file.getOriginalFilename();
        return filename != null && !filename.isBlank() ? filename : "unknown.pdf";
    }

    private String truncate(String content) {
        if (content == null) {
            return null;
        }
        return content.length() <= 240 ? content : content.substring(0, 240) + "...";
    }

    private record Evaluation(boolean hit, Integer rank, Double topScore, String retrievedSnippet) {}

    private static final class CategoryStats {
        private int hits;
        private int total;

        private double hitRate() {
            return total == 0 ? 0.0 : (double) hits / total;
        }
    }
}
