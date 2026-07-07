package com.talan.finrag.service.impl;

import com.talan.finrag.dto.BenchmarkQuestionDto;
import com.talan.finrag.dto.BenchmarkQuestionResultDto;
import com.talan.finrag.dto.BenchmarkResponseDto;
import com.talan.finrag.dto.BenchmarkRunResultDto;
import com.talan.finrag.dto.DocumentChunkDto;
import com.talan.finrag.dto.SearchResultDto;
import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.model.Chunk;
import com.talan.finrag.service.IBenchmarkService;
import com.talan.finrag.service.IChunkStorageService;
import com.talan.finrag.util.TokenChunkingAdjuster;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.text.Normalizer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class BenchmarkService implements IBenchmarkService {

    private final ParsingService parsingService;
    private final ChunkingStrategyFactory chunkingStrategyFactory;
    private final DynamicChunkingFactory dynamicChunkingFactory;
    private final TokenChunkingAdjuster tokenChunkingAdjuster;
    private final IChunkStorageService chunkStorageService;
    private final SimilaritySearchService similaritySearchService;

    @Override
    public BenchmarkResponseDto benchmarkReport(
            MultipartFile reportFile,
            MultipartFile questionsFile,
            List<String> strategies,
            List<Integer> chunkSizesTokens,
            List<Double> overlapRatios,
            int topK,
            String mode
    ) throws Exception {
        Instant startedAt = Instant.now();
        String markdown = parsingService.extractText(reportFile);
        String sourceName = resolveDocumentName(reportFile);
        List<BenchmarkQuestionDto> questions = loadQuestions(questionsFile);

        List<String> safeStrategies = sanitizeStrategies(strategies);
        List<Integer> safeChunkSizes = sanitizeChunkSizes(chunkSizesTokens);
        List<Double> safeOverlapRatios = sanitizeOverlapRatios(overlapRatios);
        String safeMode = sanitizeMode(mode);

        List<BenchmarkRunResultDto> results = new ArrayList<>();

        for (String strategy : safeStrategies) {
            for (Integer chunkSize : safeChunkSizes) {
                for (Double overlapRatio : safeOverlapRatios) {
                    results.add(runSingleBenchmark(
                            markdown,
                            sourceName,
                            questions,
                            safeMode,
                            strategy,
                            chunkSize,
                            overlapRatio,
                            topK
                    ));
                }
            }
        }

        return new BenchmarkResponseDto(
                startedAt,
                Instant.now(),
                results
        );
    }

    private BenchmarkRunResultDto runSingleBenchmark(
            String markdown,
            String sourceName,
            List<BenchmarkQuestionDto> questions,
            String mode,
            String strategy,
            Integer chunkSizeTokens,
            Double overlapRatio,
            int topK
    ) {
        String benchmarkRunId = buildBenchmarkRunId(mode, strategy, chunkSizeTokens, overlapRatio);
        int overlapTokens = calculateOverlapTokens(chunkSizeTokens, overlapRatio);

        log.info("Benchmark run {} -> mode={}, strategy={}, chunkSize={}, overlapRatio={}, overlapTokens={}",
                benchmarkRunId, mode, strategy, chunkSizeTokens, overlapRatio, overlapTokens);

        long chunkingStart = System.currentTimeMillis();
        List<Chunk> chunks = "dynamic".equalsIgnoreCase(mode)
                ? buildDynamicChunks(markdown, sourceName, strategy, chunkSizeTokens, overlapTokens)
                : buildClassicChunks(markdown, strategy, chunkSizeTokens, overlapTokens);
        long chunkingDurationMs = System.currentTimeMillis() - chunkingStart;

        long indexingStart = System.currentTimeMillis();
        chunkStorageService.store(
                chunks,
                sourceName,
                DocumentType.REPORT,
                buildStorageMetadata(mode, strategy, chunkSizeTokens, overlapTokens, benchmarkRunId)
        );
        long indexingDurationMs = System.currentTimeMillis() - indexingStart;

        List<BenchmarkQuestionResultDto> questionResults = new ArrayList<>();
        Map<String, Integer> categoryTotals = new LinkedHashMap<>();
        Map<String, Integer> categoryHits = new LinkedHashMap<>();
        double totalTopScore = 0.0;
        int topScoreCount = 0;
        int hits = 0;

        for (BenchmarkQuestionDto question : questions) {
            List<SearchResultDto> results = similaritySearchService.search(
                    question.question(),
                    topK,
                    DocumentType.REPORT,
                    benchmarkRunId
            );

            BenchmarkQuestionResultDto questionResult = evaluateQuestion(question, results);
            questionResults.add(questionResult);

            categoryTotals.merge(question.category(), 1, Integer::sum);
            if (questionResult.hit()) {
                hits++;
                categoryHits.merge(question.category(), 1, Integer::sum);
            }

            if (questionResult.topScore() != null) {
                totalTopScore += questionResult.topScore();
                topScoreCount++;
            }
        }

        Map<String, Double> hitRateByCategory = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> entry : categoryTotals.entrySet()) {
            int total = entry.getValue();
            int categoryHitCount = categoryHits.getOrDefault(entry.getKey(), 0);
            hitRateByCategory.put(entry.getKey(), total == 0 ? 0.0 : (double) categoryHitCount / total);
        }

        int scoredQuestionsCount = questions.size();
        double hitRate = scoredQuestionsCount == 0 ? 0.0 : (double) hits / scoredQuestionsCount;
        Double averageTopScore = topScoreCount == 0 ? null : totalTopScore / topScoreCount;

        return new BenchmarkRunResultDto(
                benchmarkRunId,
                mode,
                strategy,
                chunkSizeTokens,
                overlapRatio,
                overlapTokens,
                chunks.size(),
                chunkingDurationMs,
                indexingDurationMs,
                scoredQuestionsCount,
                hits,
                hitRate,
                averageTopScore,
                hitRateByCategory,
                questionResults
        );
    }

    private List<Chunk> buildClassicChunks(String markdown, String strategy, Integer maxTokens, Integer overlapTokens) {
        List<String> sections = chunkingStrategyFactory.getStrategy(strategy).chunkDocument(markdown);
        return tokenChunkingAdjuster.applyClassic(buildChunks(sections), maxTokens, overlapTokens);
    }

    private List<Chunk> buildDynamicChunks(String markdown, String sourceName, String strategy, Integer maxTokens, Integer overlapTokens) {
        List<DocumentChunkDto> chunkDtos = dynamicChunkingFactory.chunk(markdown, sourceName, strategy, maxTokens, overlapTokens);
        return buildChunksFromDynamic(chunkDtos);
    }

    private BenchmarkQuestionResultDto evaluateQuestion(BenchmarkQuestionDto question, List<SearchResultDto> results) {
        String expected = normalize(question.expectedAnswer());
        Integer rank = null;
        boolean hit = false;
        Double topScore = results.isEmpty() ? null : results.get(0).score();

        for (int i = 0; i < results.size(); i++) {
            SearchResultDto result = results.get(i);
            String content = normalize(result.content());
            if (isSimilarMatch(expected, content)) {
                hit = true;
                rank = i + 1;
                break;
            }
        }

        return new BenchmarkQuestionResultDto(
                question.id(),
                question.category(),
                hit,
                rank,
                topScore
        );
    }

    private boolean isSimilarMatch(String expected, String content) {
        if (expected.isBlank() || content.isBlank()) {
            return false;
        }

        if (content.contains(expected)) {
            return true;
        }

        String expectedCompactNumber = compactNumber(expected);
        String contentCompactNumber = compactNumber(content);
        if (!expectedCompactNumber.isBlank() && contentCompactNumber.contains(expectedCompactNumber)) {
            return true;
        }

        Set<String> expectedTokens = tokenSet(expected);
        if (expectedTokens.isEmpty()) {
            return false;
        }

        Set<String> contentTokens = tokenSet(content);
        long matchedTokens = expectedTokens.stream()
                .filter(contentTokens::contains)
                .count();

        double coverage = (double) matchedTokens / expectedTokens.size();

        if (expectedTokens.size() == 1) {
            return coverage == 1.0;
        }

        if (expectedTokens.size() <= 3) {
            return coverage >= 0.67;
        }

        return coverage >= 0.60;
    }

    private Set<String> tokenSet(String value) {
        Set<String> tokens = new HashSet<>();
        for (String token : value.split("\\s+")) {
            if (!token.isBlank()) {
                tokens.add(token);
            }
        }
        return tokens;
    }

    private String compactNumber(String value) {
        return value.replaceAll("[^0-9]", "");
    }

    private List<BenchmarkQuestionDto> loadQuestions(MultipartFile questionsFile) throws Exception {
        try (InputStream inputStream = questionsFile.getInputStream();
             Workbook workbook = new XSSFWorkbook(inputStream)) {
            Sheet sheet = workbook.getSheet("Cas Tests FinRAG");
            if (sheet == null) {
                sheet = workbook.getSheetAt(0);
            }

            DataFormatter formatter = new DataFormatter(Locale.FRANCE);
            int headerRowIndex = findHeaderRow(sheet, formatter);
            Map<String, Integer> columns = mapColumns(sheet.getRow(headerRowIndex), formatter);

            List<BenchmarkQuestionDto> questions = new ArrayList<>();
            for (int rowIndex = headerRowIndex + 1; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
                Row row = sheet.getRow(rowIndex);
                if (row == null) {
                    continue;
                }

                String idValue = getCellValue(row, columns.get("#"), formatter);
                String question = getCellValue(row, columns.get("question"), formatter);
                String expectedAnswer = getCellValue(row, columns.get("expected_answer"), formatter);

                if (idValue.isBlank() || question.isBlank()) {
                    continue;
                }

                questions.add(new BenchmarkQuestionDto(
                        parseInteger(idValue, questions.size() + 1),
                        getCellValue(row, columns.get("category"), formatter),
                        question,
                        expectedAnswer,
                        getCellValue(row, columns.get("source_pages"), formatter)
                ));
            }

            if (questions.isEmpty()) {
                throw new IllegalArgumentException("No benchmark questions could be loaded from the Excel file.");
            }

            return questions;
        }
    }

    private int findHeaderRow(Sheet sheet, DataFormatter formatter) {
        for (int rowIndex = 0; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
            Row row = sheet.getRow(rowIndex);
            if (row == null) {
                continue;
            }

            String joined = "";
            for (Cell cell : row) {
                joined += " " + formatter.formatCellValue(cell).trim().toLowerCase(Locale.ROOT);
            }

            if (joined.contains("question") && joined.contains("réponse attendue")) {
                return rowIndex;
            }
        }

        throw new IllegalArgumentException("Could not find the header row in the benchmark Excel file.");
    }

    private Map<String, Integer> mapColumns(Row headerRow, DataFormatter formatter) {
        Map<String, Integer> columns = new LinkedHashMap<>();

        for (Cell cell : headerRow) {
            String value = formatter.formatCellValue(cell).trim().toLowerCase(Locale.ROOT);
            if ("#".equals(value)) {
                columns.put("#", cell.getColumnIndex());
            } else if ("catégorie".equals(value) || "categorie".equals(value)) {
                columns.put("category", cell.getColumnIndex());
            } else if ("question".equals(value)) {
                columns.put("question", cell.getColumnIndex());
            } else if ("réponse attendue".equals(value) || "reponse attendue".equals(value)) {
                columns.put("expected_answer", cell.getColumnIndex());
            } else if ("page(s) source".equals(value) || "pages source".equals(value)) {
                columns.put("source_pages", cell.getColumnIndex());
            }
        }

        if (!columns.containsKey("#")
                || !columns.containsKey("category")
                || !columns.containsKey("question")
                || !columns.containsKey("expected_answer")) {
            throw new IllegalArgumentException("The benchmark Excel file is missing required columns.");
        }

        return columns;
    }

    private String getCellValue(Row row, Integer columnIndex, DataFormatter formatter) {
        if (columnIndex == null) {
            return "";
        }
        Cell cell = row.getCell(columnIndex);
        return cell == null ? "" : formatter.formatCellValue(cell).trim();
    }

    private int parseInteger(String value, int fallback) {
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException exception) {
            return fallback;
        }
    }

    private List<String> sanitizeStrategies(List<String> strategies) {
        if (strategies == null || strategies.isEmpty()) {
            return List.of("markdown");
        }
        return strategies.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(value -> !value.isBlank())
                .toList();
    }

    private List<Integer> sanitizeChunkSizes(List<Integer> chunkSizesTokens) {
        if (chunkSizesTokens == null || chunkSizesTokens.isEmpty()) {
            return List.of(500);
        }
        return chunkSizesTokens.stream()
                .filter(Objects::nonNull)
                .filter(value -> value > 0)
                .toList();
    }

    private List<Double> sanitizeOverlapRatios(List<Double> overlapRatios) {
        if (overlapRatios == null || overlapRatios.isEmpty()) {
            return List.of(0.15d);
        }
        return overlapRatios.stream()
                .filter(Objects::nonNull)
                .map(value -> Math.max(0d, Math.min(0.9d, value)))
                .toList();
    }

    private String sanitizeMode(String mode) {
        if (mode == null || mode.isBlank()) {
            return "dynamic";
        }
        String normalized = mode.trim().toLowerCase(Locale.ROOT);
        if (!normalized.equals("dynamic") && !normalized.equals("classic")) {
            throw new IllegalArgumentException("Mode must be 'dynamic' or 'classic'.");
        }
        return normalized;
    }

    private int calculateOverlapTokens(Integer chunkSizeTokens, Double overlapRatio) {
        if (chunkSizeTokens == null || chunkSizeTokens <= 0 || overlapRatio == null || overlapRatio <= 0) {
            return 0;
        }
        return (int) Math.round(chunkSizeTokens * overlapRatio);
    }

    private String buildBenchmarkRunId(String mode, String strategy, Integer chunkSizeTokens, Double overlapRatio) {
        String sanitizedStrategy = strategy.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-");
        String ratioPart = String.valueOf(overlapRatio).replace(".", "_");
        return "%s-%s-%s-%s-%s".formatted(
                mode,
                sanitizedStrategy,
                chunkSizeTokens,
                ratioPart,
                UUID.randomUUID().toString().substring(0, 8)
        );
    }

    private String resolveDocumentName(MultipartFile file) {
        String filename = file.getOriginalFilename();
        return filename != null && !filename.isBlank() ? filename : "unknown.pdf";
    }

    private Map<String, Object> buildStorageMetadata(
            String mode,
            String method,
            Integer maxTokens,
            Integer overlapTokens,
            String benchmarkRunId
    ) {
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("mode", mode);
        metadata.put("method", method);
        metadata.put("maxTokens", maxTokens);
        metadata.put("overlapTokens", overlapTokens);
        metadata.put("benchmarkRunId", benchmarkRunId);
        return metadata;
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

    private List<Chunk> buildChunksFromDynamic(List<DocumentChunkDto> chunkDtos) {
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

    private String normalize(String value) {
        if (value == null) {
            return "";
        }

        String normalized = Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);

        normalized = normalized
                .replace("€", " eur ")
                .replaceAll("[^a-z0-9]+", " ")
                .replaceAll("\\s+", " ")
                .trim();

        return normalized;
    }
}
