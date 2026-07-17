package com.talan.finrag.service.impl;

import com.talan.finrag.dto.ReportAnswerResponseDto;
import com.talan.finrag.dto.ReportAnswerSourceDto;
import com.talan.finrag.dto.SearchResultDto;
import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.service.IReportQaService;
import com.talan.finrag.service.ISimilaritySearchService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Slf4j
@Service
public class ReportQaService implements IReportQaService {

    private static final int EXCERPT_LIMIT = 160;
    private static final int PROMPT_CONTENT_LIMIT = 1200;
    private static final int MAX_QA_SOURCES = 3;
    private static final int MIN_RETRIEVAL_TOP_K = 8;
    private static final int RETRIEVAL_MULTIPLIER = 2;
    private static final int LLM_TIMEOUT_SECONDS = 20;
    private static final Pattern NON_ALPHANUMERIC = Pattern.compile("[^\\p{IsAlphabetic}\\p{IsDigit}]+");
    private static final Pattern DIGIT_PATTERN = Pattern.compile("\\d");
    private static final Set<String> STOP_WORDS = Set.of(
            "a", "alors", "au", "aucun", "aucune", "aux", "avec", "avoir", "bien", "car", "ce", "cela",
            "ces", "chaque", "ci", "comme", "comment", "dans", "de", "des", "du", "elle", "en", "entre",
            "est", "et", "etre", "fait", "il", "ils", "je", "la", "le", "les", "leur", "lors", "mais",
            "mes", "moi", "mon", "ne", "nos", "notre", "nous", "on", "ou", "par", "pas", "pour", "qu",
            "que", "quel", "quelle", "quelles", "quels", "qui", "sa", "se", "ses", "son", "sont", "sur",
            "te", "tes", "toi", "ton", "tu", "un", "une", "vos", "votre", "vous", "y"
    );
    private static final Set<String> GENERIC_AMOUNT_TERMS = Set.of(
            "total", "montant", "valeur", "combien", "solde", "somme", "euros", "euro", "net", "brut"
    );

    private final ISimilaritySearchService similaritySearchService;
    private final ChatClient chatClient;
    private final ExecutorService llmExecutor = Executors.newSingleThreadExecutor();

    public ReportQaService(ISimilaritySearchService similaritySearchService, ChatModel chatModel) {
        this.similaritySearchService = similaritySearchService;
        this.chatClient = ChatClient.create(chatModel);
    }

    @Override
    public ReportAnswerResponseDto askReport(String query, int topK) {
        long startedAt = System.currentTimeMillis();
        int effectiveTopK = Math.max(1, Math.min(topK, MAX_QA_SOURCES));

        List<SearchResultDto> rawSources = similaritySearchService.search(
                query,
                Math.max(effectiveTopK * RETRIEVAL_MULTIPLIER, MIN_RETRIEVAL_TOP_K),
                DocumentType.REPORT,
                null
        );
        long retrievalDurationMs = System.currentTimeMillis() - startedAt;

        List<SearchResultDto> sources = selectQaSources(rawSources, effectiveTopK, query);

        if (sources.isEmpty()) {
            log.info("Report QA finished without sources in {} ms", System.currentTimeMillis() - startedAt);
            return new ReportAnswerResponseDto(
                    "I could not find relevant report chunks for this question.",
                    List.of()
            );
        }

        String prompt = buildPrompt(query, sources);
        long generationStartedAt = System.currentTimeMillis();
        String answer = generateAnswerWithFallback(query, prompt, sources);
        long generationDurationMs = System.currentTimeMillis() - generationStartedAt;

        log.info(
                "Report QA completed in {} ms (retrieval={} ms, generation={} ms, sources={})",
                System.currentTimeMillis() - startedAt,
                retrievalDurationMs,
                generationDurationMs,
                sources.size()
        );

        return new ReportAnswerResponseDto(
                sanitizeAnswer(answer),
                sources.stream()
                        .map(this::toSourceDto)
                        .toList()
        );
    }

    private String generateAnswerWithFallback(String query, String prompt, List<SearchResultDto> sources) {
        try {
            CompletableFuture<String> future = CompletableFuture.supplyAsync(() -> chatClient.prompt()
                    .user(prompt)
                    .call()
                    .content(), llmExecutor);

            String answer = future.get(LLM_TIMEOUT_SECONDS, TimeUnit.SECONDS);

            if (answer != null && !answer.isBlank()) {
                return answer;
            }

            log.warn("LLM returned an empty answer for query '{}', using fallback", query);
        }
        catch (TimeoutException exception) {
            log.warn("LLM generation timed out after {} seconds for query '{}', using fallback",
                    LLM_TIMEOUT_SECONDS, query);
        }
        catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            log.warn("LLM generation was interrupted for query '{}', using fallback", query, exception);
        }
        catch (ExecutionException exception) {
            log.warn("LLM generation failed for query '{}', using fallback", query, exception.getCause());
        }
        catch (Exception exception) {
            log.warn("LLM generation failed for query '{}', using fallback", query, exception);
        }

        return buildFallbackAnswer(query, sources);
    }

    private String buildFallbackAnswer(String query, List<SearchResultDto> sources) {
        SearchResultDto topSource = sources.get(0);
        String fullPassage = normalizeWhitespace(topSource.content());

        if (fullPassage.isBlank()) {
            return "A relevant report chunk was found, but no concise answer could be generated.";
        }

        return "I could not generate a precise answer for the question \"" + query + "\". "
                + "The most relevant retrieved passage is: " + fullPassage;
    }

    private String buildPrompt(String query, List<SearchResultDto> sources) {
        StringBuilder context = new StringBuilder();

        for (int i = 0; i < sources.size(); i++) {
            SearchResultDto source = sources.get(i);
            Map<String, Object> metadata = source.metadata();
            context.append("Source ").append(i + 1).append('\n')
                    .append("File: ").append(readSourceName(metadata)).append('\n')
                    .append("Page start: ").append(readInteger(metadata, "pageStart")).append('\n')
                    .append("Page end: ").append(readInteger(metadata, "pageEnd")).append('\n')
                    .append("Score: ").append(source.score()).append('\n')
                    .append("Content:\n").append(shortenForPrompt(source.content())).append("\n\n");
        }

        return """
                You are a financial RAG assistant.
                Answer the user's question only from the provided context.
                If the context is not enough, say that the answer is not available in the indexed report.
                Keep the answer concise, factual, and under 3 short sentences.
                Answer in the same language as the user's question.
                Do not quote irrelevant passages.
                If the question asks for an amount, return the amount when present.
                If the context states that something is not recognized or not booked, say that clearly.

                User question:
                %s

                Context:
                %s
                """.formatted(query, context);
    }

    private List<SearchResultDto> selectQaSources(List<SearchResultDto> rawSources, int topK, String query) {
        List<SearchResultDto> nonBenchmarkSources = rawSources.stream()
                .filter(source -> !isBenchmarkChunk(source))
                .toList();

        List<SearchResultDto> preferredSources = nonBenchmarkSources.isEmpty() ? rawSources : nonBenchmarkSources;
        Set<String> queryTerms = extractQueryTerms(query);

        LinkedHashMap<String, SearchResultDto> uniqueSources = new LinkedHashMap<>();
        List<SearchResultDto> rankedSources = preferredSources.stream()
                .sorted(Comparator
                        .comparingDouble((SearchResultDto source) -> scoreQaSource(source, queryTerms))
                        .reversed()
                        .thenComparing(source -> source.score() == null ? 0.0 : source.score(), Comparator.reverseOrder()))
                .toList();

        for (SearchResultDto source : rankedSources) {
            uniqueSources.putIfAbsent(buildSourceKey(source), source);
            if (uniqueSources.size() >= topK) {
                break;
            }
        }

        return uniqueSources.values().stream()
                .limit(topK)
                .toList();
    }

    private double scoreQaSource(SearchResultDto source, Set<String> queryTerms) {
        double vectorScore = source.score() == null ? 0.0 : source.score();
        Map<String, Object> metadata = source.metadata();
        String normalizedContent = normalize(source.content());
        String normalizedSourceName = normalize(readSourceName(metadata));
        String normalizedSectionTitle = normalize(readString(metadata, "sectionTitle"));
        String chunkType = normalize(readString(metadata, "chunkType"));
        Set<String> nonNumericTerms = queryTerms.stream()
                .filter(term -> !term.matches("\\d+"))
                .collect(Collectors.toSet());
        Set<String> subjectTerms = nonNumericTerms.stream()
                .filter(term -> !GENERIC_AMOUNT_TERMS.contains(term))
                .collect(Collectors.toSet());

        long matchingTerms = queryTerms.stream()
                .filter(term -> normalizedContent.contains(term)
                        || normalizedSectionTitle.contains(term)
                        || normalizedSourceName.contains(term))
                .count();
        long matchingNonNumericTerms = nonNumericTerms.stream()
                .filter(term -> normalizedContent.contains(term)
                        || normalizedSectionTitle.contains(term)
                        || normalizedSourceName.contains(term))
                .count();
        long matchingSubjectTerms = subjectTerms.stream()
                .filter(term -> normalizedContent.contains(term)
                        || normalizedSectionTitle.contains(term)
                        || normalizedSourceName.contains(term))
                .count();
        long titleMatches = nonNumericTerms.stream()
                .filter(normalizedSectionTitle::contains)
                .count();
        long subjectTitleMatches = subjectTerms.stream()
                .filter(normalizedSectionTitle::contains)
                .count();

        double lexicalBoost = matchingTerms * 0.12;
        double specificLexicalBoost = matchingNonNumericTerms * 0.18;
        double subjectBoost = matchingSubjectTerms * 0.28;
        double titleBoost = titleMatches * 0.15;
        double subjectTitleBoost = subjectTitleMatches * 0.35;
        double amountQuestionBoost = isAmountLikeQuestion(queryTerms)
                && matchingSubjectTerms > 0
                && containsNumericEvidence(source.content())
                ? 0.10
                : 0.0;
        double tableBoost = isAmountLikeQuestion(queryTerms)
                && matchingSubjectTerms > 0
                && "table".equals(chunkType)
                ? 0.08
                : 0.0;
        double sectionBoost = matchesQuestionStructure(normalizedSectionTitle, queryTerms)
                ? 0.05
                : 0.0;
        double genericNarrativePenalty = matchingTerms == 0 && looksGenericNarrative(normalizedContent, normalizedSectionTitle)
                ? 0.10
                : 0.0;
        double weakTablePenalty = isAmountLikeQuestion(queryTerms)
                && "table".equals(chunkType)
                && matchingSubjectTerms == 0
                ? 0.18
                : 0.0;
        double dateOnlyPenalty = matchingTerms > 0 && matchingNonNumericTerms == 0
                ? 0.12
                : 0.0;
        double genericTermOnlyPenalty = isAmountLikeQuestion(queryTerms)
                && matchingNonNumericTerms > 0
                && matchingSubjectTerms == 0
                ? 0.22
                : 0.0;
        double titleMismatchPenalty = isAmountLikeQuestion(queryTerms)
                && "table".equals(chunkType)
                && matchingSubjectTerms > 0
                && subjectTitleMatches == 0
                ? 0.10
                : 0.0;

        return vectorScore
                + lexicalBoost
                + specificLexicalBoost
                + subjectBoost
                + titleBoost
                + subjectTitleBoost
                + amountQuestionBoost
                + tableBoost
                + sectionBoost
                - genericNarrativePenalty
                - weakTablePenalty
                - dateOnlyPenalty
                - genericTermOnlyPenalty
                - titleMismatchPenalty;
    }

    private boolean isBenchmarkChunk(SearchResultDto source) {
        Map<String, Object> metadata = source.metadata();
        return metadata != null && metadata.containsKey("benchmarkRunId");
    }

    private String buildSourceKey(SearchResultDto source) {
        Map<String, Object> metadata = source.metadata();
        return "%s|%s|%s|%s".formatted(
                readSourceName(metadata),
                readInteger(metadata, "pageStart"),
                readInteger(metadata, "pageEnd"),
                shorten(source.content())
        );
    }

    private ReportAnswerSourceDto toSourceDto(SearchResultDto source) {
        Map<String, Object> metadata = source.metadata();
        return new ReportAnswerSourceDto(
                readSourceName(metadata),
                readInteger(metadata, "pageStart"),
                readInteger(metadata, "pageEnd"),
                source.score(),
                shorten(source.content())
        );
    }

    private String shorten(String content) {
        return shorten(content, EXCERPT_LIMIT);
    }

    private String shortenForPrompt(String content) {
        return shorten(content, PROMPT_CONTENT_LIMIT);
    }

    private String shorten(String content, int limit) {
        if (content == null) {
            return "";
        }
        String normalized = normalizeWhitespace(content);
        if (normalized.length() <= limit) {
            return normalized;
        }
        return normalized.substring(0, limit) + "...";
    }

    private String normalizeWhitespace(String content) {
        if (content == null) {
            return "";
        }

        return content.replace("\r", " ")
                .replace("\n", " ")
                .trim();
    }

    private String sanitizeAnswer(String answer) {
        if (answer == null || answer.isBlank()) {
            return "No answer was generated.";
        }
        return answer.trim();
    }

    private String readString(Map<String, Object> metadata, String key) {
        if (metadata == null) {
            return null;
        }
        Object value = metadata.get(key);
        return value == null ? null : String.valueOf(value);
    }

    private String readSourceName(Map<String, Object> metadata) {
        String sourceName = readString(metadata, "sourceName");
        if (sourceName != null && !sourceName.isBlank()) {
            return sourceName;
        }

        String source = readString(metadata, "source");
        if (source != null && !source.isBlank()) {
            return source;
        }

        return readString(metadata, "filename");
    }

    private Integer readInteger(Map<String, Object> metadata, String key) {
        if (metadata == null) {
            return null;
        }
        Object value = metadata.get(key);
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.intValue();
        }
        try {
            return Integer.parseInt(String.valueOf(value));
        }
        catch (NumberFormatException exception) {
            log.debug("Unable to parse '{}' metadata value '{}' as integer", key, value);
            return null;
        }
    }

    private Set<String> extractQueryTerms(String query) {
        if (query == null || query.isBlank()) {
            return Set.of();
        }

        return NON_ALPHANUMERIC.splitAsStream(normalize(query))
                .map(String::trim)
                .filter(token -> token.length() >= 4)
                .filter(token -> !STOP_WORDS.contains(token))
                .collect(Collectors.toCollection(HashSet::new));
    }

    private boolean isAmountLikeQuestion(Set<String> queryTerms) {
        return queryTerms.stream().anyMatch(term ->
                term.matches("\\d+")
                        || term.equals("montant")
                        || term.equals("total")
                        || term.equals("actif")
                        || term.equals("passif")
                        || term.equals("resultat")
                        || term.equals("resultatnet")
                        || term.equals("chiffre")
                        || term.equals("affaires")
        );
    }

    private boolean containsNumericEvidence(String content) {
        if (content == null || content.isBlank()) {
            return false;
        }

        return DIGIT_PATTERN.matcher(content).find();
    }

    private boolean matchesQuestionStructure(String normalizedSectionTitle, Set<String> queryTerms) {
        if (normalizedSectionTitle.isBlank() || queryTerms.isEmpty()) {
            return false;
        }

        long matches = queryTerms.stream()
                .filter(normalizedSectionTitle::contains)
                .count();

        return matches > 0;
    }

    private boolean looksGenericNarrative(String normalizedContent, String normalizedSectionTitle) {
        return normalizedSectionTitle.contains("opinion")
                || normalizedSectionTitle.contains("referentiel")
                || normalizedSectionTitle.contains("verification")
                || normalizedSectionTitle.contains("responsabilite")
                || normalizedContent.contains("nous avons effectue l'audit")
                || normalizedContent.contains("nous certifions que les comptes annuels");
    }

    private String normalize(String value) {
        if (value == null) {
            return "";
        }

        String normalized = Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");

        return normalized.toLowerCase(Locale.ROOT);
    }
}
