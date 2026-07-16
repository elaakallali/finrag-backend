package com.talan.finrag.service.impl;

import com.talan.finrag.dto.MultiStoreSearchResultDto;
import com.talan.finrag.dto.SearchResultDto;
import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.service.IMultiStoreSearchService;
import com.talan.finrag.service.ISimilaritySearchService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class MultiStoreSearchService implements IMultiStoreSearchService {

    private static final int MIN_RETRIEVAL_TOP_K = 8;
    private static final int RETRIEVAL_MULTIPLIER = 3;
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

    @Override
    public List<MultiStoreSearchResultDto> search(String query, int topK) {
        int effectiveTopK = Math.max(1, topK);
        int retrievalTopK = Math.max(effectiveTopK * RETRIEVAL_MULTIPLIER, MIN_RETRIEVAL_TOP_K);
        log.info("Multi-store search for '{}' (topK={})", query, effectiveTopK);

        CompletableFuture<List<SearchResultDto>> reportFuture = CompletableFuture.supplyAsync(
                () -> similaritySearchService.search(query, retrievalTopK, DocumentType.REPORT, null)
        );
        CompletableFuture<List<SearchResultDto>> regulationFuture = CompletableFuture.supplyAsync(
                () -> similaritySearchService.search(query, retrievalTopK, DocumentType.REGULATION, null)
        );

        try {
            CompletableFuture.allOf(reportFuture, regulationFuture).join();

            List<MultiStoreSearchResultDto> merged = new ArrayList<>();
            merged.addAll(reportFuture.get().stream()
                    .map(result -> toMultiStoreResult(result, DocumentType.REPORT))
                    .toList());
            merged.addAll(regulationFuture.get().stream()
                    .map(result -> toMultiStoreResult(result, DocumentType.REGULATION))
                    .toList());

            Set<String> queryTerms = extractQueryTerms(query);
            List<MultiStoreSearchResultDto> ranked = deduplicateAndRank(merged, queryTerms);
            return selectBalancedResults(ranked, effectiveTopK);
        }
        catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Multi-store search was interrupted", exception);
        }
        catch (ExecutionException exception) {
            throw new IllegalStateException("Multi-store search failed", exception.getCause());
        }
    }

    private MultiStoreSearchResultDto toMultiStoreResult(SearchResultDto result, DocumentType documentType) {
        return new MultiStoreSearchResultDto(
                result.content(),
                result.metadata(),
                result.score(),
                documentType
        );
    }

    private List<MultiStoreSearchResultDto> deduplicateAndRank(
            List<MultiStoreSearchResultDto> merged,
            Set<String> queryTerms
    ) {
        LinkedHashMap<String, MultiStoreSearchResultDto> uniqueResults = new LinkedHashMap<>();

        for (MultiStoreSearchResultDto result : merged.stream()
                .sorted(Comparator
                        .comparingDouble((MultiStoreSearchResultDto candidate) -> scoreResult(candidate, queryTerms))
                        .reversed()
                        .thenComparing(MultiStoreSearchResultDto::score, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList()) {
            uniqueResults.putIfAbsent(buildDedupKey(result), result);
        }

        return uniqueResults.values().stream()
                .sorted(Comparator
                        .comparingDouble((MultiStoreSearchResultDto candidate) -> scoreResult(candidate, queryTerms))
                        .reversed()
                        .thenComparing(MultiStoreSearchResultDto::score, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    private List<MultiStoreSearchResultDto> selectBalancedResults(List<MultiStoreSearchResultDto> ranked, int topK) {
        List<MultiStoreSearchResultDto> reportResults = ranked.stream()
                .filter(result -> result.documentType() == DocumentType.REPORT)
                .toList();
        List<MultiStoreSearchResultDto> regulationResults = ranked.stream()
                .filter(result -> result.documentType() == DocumentType.REGULATION)
                .toList();

        List<MultiStoreSearchResultDto> selected = new ArrayList<>();
        Set<String> selectedKeys = new HashSet<>();

        addFirstIfPresent(selected, selectedKeys, reportResults);
        addFirstIfPresent(selected, selectedKeys, regulationResults);

        for (MultiStoreSearchResultDto result : ranked) {
            if (selected.size() >= topK) {
                break;
            }

            String key = buildDedupKey(result);
            if (selectedKeys.add(key)) {
                selected.add(result);
            }
        }

        selected.sort(Comparator
                .comparing(MultiStoreSearchResultDto::score, Comparator.nullsLast(Comparator.reverseOrder())));

        return selected.stream()
                .limit(topK)
                .toList();
    }

    private void addFirstIfPresent(
            List<MultiStoreSearchResultDto> selected,
            Set<String> selectedKeys,
            List<MultiStoreSearchResultDto> candidates
    ) {
        if (candidates.isEmpty()) {
            return;
        }

        MultiStoreSearchResultDto first = candidates.get(0);
        String key = buildDedupKey(first);
        if (selectedKeys.add(key)) {
            selected.add(first);
        }
    }

    private double scoreResult(MultiStoreSearchResultDto result, Set<String> queryTerms) {
        double vectorScore = result.score() == null ? 0.0 : result.score();
        Map<String, Object> metadata = result.metadata();
        String normalizedContent = normalize(result.content());
        String normalizedSectionTitle = normalize(readString(metadata, "sectionTitle"));
        String normalizedSourceName = normalize(readString(metadata, "sourceName"));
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
                && containsNumericEvidence(result.content())
                ? 0.10
                : 0.0;
        double tableBoost = isAmountLikeQuestion(queryTerms)
                && matchingSubjectTerms > 0
                && "table".equals(chunkType)
                ? 0.08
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
        double regulationReferenceBoost = result.documentType() == DocumentType.REGULATION
                && (normalizedContent.contains("anc")
                || normalizedContent.contains("pcg")
                || normalizedContent.contains("cg")
                || normalizedContent.contains("article"))
                ? 0.03
                : 0.0;

        return vectorScore
                + lexicalBoost
                + specificLexicalBoost
                + subjectBoost
                + titleBoost
                + subjectTitleBoost
                + amountQuestionBoost
                + tableBoost
                + regulationReferenceBoost
                - genericNarrativePenalty
                - weakTablePenalty
                - dateOnlyPenalty
                - genericTermOnlyPenalty
                - titleMismatchPenalty;
    }

    private String buildDedupKey(MultiStoreSearchResultDto result) {
        Map<String, Object> metadata = result.metadata();
        return "%s|%s|%s|%s|%s".formatted(
                result.documentType(),
                readString(metadata, "sourceName"),
                readString(metadata, "pageStart"),
                readString(metadata, "pageEnd"),
                shorten(normalize(result.content()))
        );
    }

    private String readString(Map<String, Object> metadata, String key) {
        if (metadata == null) {
            return null;
        }

        Object value = metadata.get(key);
        if (value == null && "sourceName".equals(key)) {
            value = metadata.get("source");
        }
        if (value == null && "sourceName".equals(key)) {
            value = metadata.get("filename");
        }

        return value == null ? null : String.valueOf(value);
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

    private String shorten(String content) {
        if (content == null) {
            return "";
        }

        String normalized = content.replaceAll("\\s+", " ").trim();
        if (normalized.length() <= 180) {
            return normalized;
        }

        return normalized.substring(0, 180);
    }
}
