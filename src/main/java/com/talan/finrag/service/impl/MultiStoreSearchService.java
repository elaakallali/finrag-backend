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
    private static final double COMPETITIVE_SCORE_RATIO = 0.92;
    private static final double COMPETITIVE_SCORE_GAP = 0.05;
    private static final Set<String> STOP_WORDS = Set.of(
            "a", "an", "au", "aux", "avec", "car", "ce", "ces", "comment", "dans", "de", "des", "do", "does",
            "du", "elle", "en", "est", "et", "for", "how", "il", "is", "la", "le", "les", "leur", "leurs",
            "mais", "on", "ou", "par", "pas", "pour", "que", "quel", "quelle", "quelles", "quels", "qui",
            "sa", "ses", "si", "son", "sur", "the", "to", "un", "une", "what", "when", "where", "with"
    );
    private static final Set<String> AMOUNT_TERMS = Set.of(
            "amount", "chiffre", "combien", "montant", "net", "solde", "somme", "total", "valeur"
    );
    private static final Set<String> EVOLUTION_TERMS = Set.of(
            "between", "compare", "comparison", "evolution", "evolue", "variation", "vs", "versus"
    );
    private static final Set<String> CONFORMITY_TERMS = Set.of(
            "anc", "article", "art", "code", "compliance", "conforme", "conformite", "crr", "ifrs", "ias",
            "legal", "legale", "loi", "mifid", "norme", "pcg", "reglement", "regulation", "rule", "standard"
    );
    private static final Set<String> LOAN_TERMS = Set.of(
            "borrowings", "caution", "credit", "credit-bail", "debt", "debts", "dette", "dettes", "emprunt",
            "emprunts", "garantie", "garanties", "lease", "loan", "loans", "nantissement", "pret", "prets"
    );
    private static final Set<String> PROVISION_TERMS = Set.of(
            "charge", "charges", "contingency", "indemnite", "provision", "provisions", "retirement", "retraite",
            "risk", "risks", "risque", "risques"
    );
    private static final Set<String> REPORT_TERMS = Set.of(
            "actif", "annexe", "asset", "balance", "bilan", "cash", "charges", "chiffre", "compte", "debt",
            "dettes", "equity", "finance", "financier", "immobilisations", "income", "passif", "produits",
            "report", "reporting", "resultat", "revenue", "tresorerie"
    );
    private static final Pattern NUMERIC_PATTERN = Pattern.compile("\\b\\d{1,3}(?:[ .]\\d{3})*(?:,\\d+)?\\b");
    private static final Pattern DATE_PATTERN = Pattern.compile("\\b\\d{1,2}/\\d{1,2}/\\d{2,4}\\b|\\b20\\d{2}\\b");
    private static final Pattern LEGAL_REFERENCE_PATTERN = Pattern.compile(
            "\\b(?:anc|ifrs|ias|crr|mifid|pcg)\\b|\\bart\\.?\\s*\\d+|\\barticle\\s+\\d+",
            Pattern.CASE_INSENSITIVE
    );
    private final ISimilaritySearchService similaritySearchService;

    @Override
    public List<MultiStoreSearchResultDto> search(String query, int topK) {
        return search(query, topK, null);
    }

    @Override
    public List<MultiStoreSearchResultDto> search(String query, int topK, String reportIngestionKey) {
        int effectiveTopK = Math.max(1, topK);
        int retrievalTopK = Math.max(effectiveTopK * RETRIEVAL_MULTIPLIER, MIN_RETRIEVAL_TOP_K);
        log.info("Multi-store search for '{}' (topK={})", query, effectiveTopK);

        CompletableFuture<List<SearchResultDto>> reportFuture = CompletableFuture.supplyAsync(
                () -> searchReports(query, retrievalTopK, reportIngestionKey)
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

            QuestionIntent intent = classifyIntent(query);
            List<MultiStoreSearchResultDto> ranked = deduplicateAndRank(merged, query, intent);
            return selectBalancedResults(ranked, effectiveTopK, intent, query);
        }
        catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Multi-store search was interrupted", exception);
        }
        catch (ExecutionException exception) {
            throw new IllegalStateException("Multi-store search failed", exception.getCause());
        }
    }

    private List<SearchResultDto> searchReports(String query, int retrievalTopK, String reportIngestionKey) {
        if (reportIngestionKey == null || reportIngestionKey.isBlank()) {
            return similaritySearchService.search(query, retrievalTopK, DocumentType.REPORT, null);
        }

        return similaritySearchService.search(
                query,
                retrievalTopK,
                DocumentType.REPORT,
                null,
                Map.of("ingestionKey", reportIngestionKey)
        );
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
            String query,
            QuestionIntent intent
    ) {
        LinkedHashMap<String, MultiStoreSearchResultDto> uniqueResults = new LinkedHashMap<>();
        Set<String> queryTerms = extractQueryTerms(query);

        for (MultiStoreSearchResultDto result : merged.stream()
                .sorted(Comparator
                        .comparingDouble((MultiStoreSearchResultDto candidate) -> scoreResult(candidate, queryTerms, intent))
                        .reversed()
                        .thenComparing(MultiStoreSearchResultDto::score, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList()) {
            uniqueResults.putIfAbsent(buildDedupKey(result), result);
        }

        return uniqueResults.values().stream()
                .sorted(Comparator
                        .comparingDouble((MultiStoreSearchResultDto candidate) -> scoreResult(candidate, queryTerms, intent))
                        .reversed()
                        .thenComparing(MultiStoreSearchResultDto::score, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    private List<MultiStoreSearchResultDto> selectBalancedResults(
            List<MultiStoreSearchResultDto> ranked,
            int topK,
            QuestionIntent intent,
            String query
    ) {
        List<MultiStoreSearchResultDto> reportResults = ranked.stream()
                .filter(result -> result.documentType() == DocumentType.REPORT)
                .toList();
        List<MultiStoreSearchResultDto> regulationResults = ranked.stream()
                .filter(result -> result.documentType() == DocumentType.REGULATION)
                .toList();

        List<MultiStoreSearchResultDto> selected = new ArrayList<>();
        Set<String> selectedKeys = new HashSet<>();

        MultiStoreSearchResultDto bestOverall = ranked.isEmpty() ? null : ranked.get(0);
        if (bestOverall != null) {
            addIfAbsent(selected, selectedKeys, bestOverall);
        }

        if (bestOverall != null && bestOverall.documentType() == DocumentType.REPORT) {
            addFirstIfCompetitive(selected, selectedKeys, regulationResults, bestOverall.score());
        }
        else if (bestOverall != null) {
            addFirstIfCompetitive(selected, selectedKeys, reportResults, bestOverall.score());
        }

        if (requiresMixedSources(intent, query)) {
            addFirstIfPresent(selected, selectedKeys, reportResults);
            addFirstIfPresent(selected, selectedKeys, regulationResults);
        }

        for (MultiStoreSearchResultDto result : ranked) {
            if (selected.size() >= topK) {
                break;
            }

            addIfAbsent(selected, selectedKeys, result);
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

        addIfAbsent(selected, selectedKeys, candidates.get(0));
    }

    private void addFirstIfCompetitive(
            List<MultiStoreSearchResultDto> selected,
            Set<String> selectedKeys,
            List<MultiStoreSearchResultDto> candidates,
            Double referenceScore
    ) {
        if (candidates.isEmpty()) {
            return;
        }

        MultiStoreSearchResultDto first = candidates.get(0);
        if (isCompetitive(first.score(), referenceScore)) {
            addIfAbsent(selected, selectedKeys, first);
        }
    }

    private boolean isCompetitive(Double candidateScore, Double referenceScore) {
        if (candidateScore == null || referenceScore == null) {
            return false;
        }

        return candidateScore >= referenceScore * COMPETITIVE_SCORE_RATIO
                || (referenceScore - candidateScore) <= COMPETITIVE_SCORE_GAP;
    }

    private void addIfAbsent(
            List<MultiStoreSearchResultDto> selected,
            Set<String> selectedKeys,
            MultiStoreSearchResultDto candidate
    ) {
        String key = buildDedupKey(candidate);
        if (selectedKeys.add(key)) {
            selected.add(candidate);
        }
    }

    private String buildDedupKey(MultiStoreSearchResultDto result) {
        Map<String, Object> metadata = result.metadata();
        return "%s|%s|%s|%s|%s".formatted(
                result.documentType(),
                readString(metadata, "sourceName"),
                readString(metadata, "pageStart"),
                readString(metadata, "pageEnd"),
                shorten(result.content())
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

    private QuestionIntent classifyIntent(String query) {
        String normalized = normalize(query);
        Set<String> queryTerms = extractQueryTerms(query);

        if (containsAny(queryTerms, LOAN_TERMS)) {
            return QuestionIntent.LOANS;
        }
        if (containsAny(queryTerms, PROVISION_TERMS)) {
            return QuestionIntent.PROVISIONS;
        }
        if (containsAny(queryTerms, CONFORMITY_TERMS)) {
            return containsAny(queryTerms, REPORT_TERMS)
                    ? QuestionIntent.MULTI_SOURCE
                    : QuestionIntent.CONFORMITY;
        }
        if (containsAny(queryTerms, EVOLUTION_TERMS) || normalized.contains("entre ") || normalized.contains("between ")) {
            return QuestionIntent.EVOLUTION;
        }
        if (startsWithYesNoCue(normalized)) {
            return QuestionIntent.YES_NO;
        }
        if (containsAny(queryTerms, AMOUNT_TERMS) || normalized.contains("31/12/") || normalized.contains("20")) {
            return QuestionIntent.AMOUNT;
        }
        return QuestionIntent.EXPLANATION;
    }

    private double scoreResult(MultiStoreSearchResultDto result, Set<String> queryTerms, QuestionIntent intent) {
        double vectorScore = result.score() == null ? 0.0 : result.score();
        Map<String, Object> metadata = result.metadata();
        String content = normalize(result.content());
        String sectionTitle = normalize(readString(metadata, "sectionTitle"));
        String chunkType = normalize(readString(metadata, "chunkType"));
        String sourceName = normalize(readString(metadata, "sourceName"));
        String combined = (sectionTitle + " " + content + " " + sourceName).trim();

        long lexicalMatches = queryTerms.stream()
                .filter(combined::contains)
                .count();
        long titleMatches = queryTerms.stream()
                .filter(sectionTitle::contains)
                .count();

        boolean hasNumbers = NUMERIC_PATTERN.matcher(content).find();
        boolean hasDates = DATE_PATTERN.matcher(content).find();
        boolean tableLike = isTableLike(content, chunkType);
        boolean accountingLike = looksAccountingLike(content, sectionTitle);
        boolean regulationLike = looksRegulationLike(content, sectionTitle, sourceName);
        boolean comparisonLike = looksComparisonLike(content);
        boolean listLike = looksListLike(content);
        boolean explicitAnswerLike = looksExplicitAnswerLike(content);
        boolean genericNarrative = looksGenericNarrative(content, sectionTitle);

        double score = vectorScore;
        score += lexicalMatches * 0.035;
        score += titleMatches * 0.05;

        switch (intent) {
            case AMOUNT -> {
                score += hasNumbers ? 0.22 : -0.08;
                score += tableLike ? 0.12 : 0.0;
                score += accountingLike ? 0.12 : 0.0;
                score += regulationLike ? -0.10 : 0.0;
            }
            case YES_NO -> {
                score += explicitAnswerLike ? 0.12 : 0.0;
                score += accountingLike ? 0.08 : 0.0;
                score += regulationLike ? -0.03 : 0.0;
            }
            case EVOLUTION -> {
                score += comparisonLike ? 0.20 : -0.04;
                score += hasNumbers ? 0.12 : 0.0;
                score += hasDates ? 0.08 : 0.0;
                score += tableLike ? 0.08 : 0.0;
                score += regulationLike ? -0.10 : 0.0;
            }
            case CONFORMITY -> {
                score += regulationLike ? 0.20 : 0.0;
                score += accountingLike ? 0.05 : 0.0;
                score += hasLegalReference(content) ? 0.15 : 0.0;
            }
            case LOANS -> {
                score += containsAny(content, LOAN_TERMS) || containsAny(sectionTitle, LOAN_TERMS) ? 0.22 : -0.04;
                score += hasNumbers ? 0.10 : 0.0;
                score += listLike ? 0.08 : 0.0;
                score += regulationLike ? -0.08 : 0.0;
            }
            case PROVISIONS -> {
                score += containsAny(content, PROVISION_TERMS) || containsAny(sectionTitle, PROVISION_TERMS) ? 0.24 : -0.04;
                score += hasNumbers ? 0.10 : 0.0;
                score += accountingLike ? 0.10 : 0.0;
            }
            case MULTI_SOURCE -> {
                score += regulationLike ? 0.12 : 0.0;
                score += accountingLike ? 0.12 : 0.0;
                score += hasLegalReference(content) ? 0.12 : 0.0;
            }
            case EXPLANATION -> {
                score += accountingLike ? 0.08 : 0.0;
                score += regulationLike ? 0.04 : 0.0;
            }
        }

        if (genericNarrative) {
            score -= 0.12;
        }

        if (intent == QuestionIntent.AMOUNT && !hasNumbers) {
            score -= 0.08;
        }

        return score;
    }

    private boolean requiresMixedSources(QuestionIntent intent, String query) {
        if (intent == QuestionIntent.MULTI_SOURCE) {
            return true;
        }
        if (intent != QuestionIntent.CONFORMITY) {
            return false;
        }

        Set<String> queryTerms = extractQueryTerms(query);
        return containsAny(queryTerms, REPORT_TERMS);
    }

    private Set<String> extractQueryTerms(String query) {
        return Pattern.compile("[^\\p{L}\\p{Nd}/-]+")
                .splitAsStream(normalize(query))
                .filter(term -> term != null && !term.isBlank())
                .filter(term -> !STOP_WORDS.contains(term))
                .collect(Collectors.toCollection(HashSet::new));
    }

    private boolean startsWithYesNoCue(String normalizedQuery) {
        return normalizedQuery.startsWith("est ")
                || normalizedQuery.startsWith("is ")
                || normalizedQuery.startsWith("does ")
                || normalizedQuery.startsWith("do ")
                || normalizedQuery.contains(" est-il")
                || normalizedQuery.contains(" est elle")
                || normalizedQuery.contains(" dispose-t-elle")
                || normalizedQuery.contains(" y a-t-il");
    }

    private boolean looksAccountingLike(String content, String sectionTitle) {
        String combined = (sectionTitle + " " + content).trim();
        return containsAny(combined, REPORT_TERMS)
                || combined.contains("etat exprime en euros")
                || combined.contains("compte de resultat")
                || combined.contains("bilan");
    }

    private boolean looksRegulationLike(String content, String sectionTitle, String sourceName) {
        String combined = (sourceName + " " + sectionTitle + " " + content).trim();
        return containsAny(combined, CONFORMITY_TERMS) || hasLegalReference(combined);
    }

    private boolean looksComparisonLike(String content) {
        return DATE_PATTERN.matcher(content).results().count() >= 2
                || content.contains("variation")
                || content.contains("evolution")
                || content.contains("2024")
                || content.contains("2025");
    }

    private boolean looksListLike(String content) {
        return content.contains(" - ")
                || content.contains("•")
                || content.contains("|")
                || content.contains("1)")
                || content.contains("2)");
    }

    private boolean looksExplicitAnswerLike(String content) {
        return content.contains("oui")
                || content.contains("non")
                || content.contains("n'est pas")
                || content.contains("not")
                || content.contains("yes")
                || content.contains("no");
    }

    private boolean looksGenericNarrative(String content, String sectionTitle) {
        String combined = (sectionTitle + " " + content).trim();
        return combined.contains("nous avons effectue l'audit")
                || combined.contains("assemblee generale")
                || combined.contains("opinion")
                || combined.contains("regles et methodes comptables")
                || combined.contains("societe par actions simplifiee");
    }

    private boolean isTableLike(String content, String chunkType) {
        return "table".equals(chunkType)
                || content.contains("|")
                || content.lines().limit(4).filter(line -> line.contains("|")).count() >= 2;
    }

    private boolean hasLegalReference(String value) {
        return LEGAL_REFERENCE_PATTERN.matcher(value).find();
    }

    private boolean containsAny(Set<String> values, Set<String> referenceTerms) {
        return values.stream().anyMatch(referenceTerms::contains);
    }

    private boolean containsAny(String value, Set<String> referenceTerms) {
        return referenceTerms.stream().anyMatch(value::contains);
    }

    private String normalize(String value) {
        if (value == null) {
            return "";
        }

        String normalized = Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");
        return normalized.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }

    private enum QuestionIntent {
        AMOUNT,
        YES_NO,
        EVOLUTION,
        CONFORMITY,
        LOANS,
        PROVISIONS,
        EXPLANATION,
        MULTI_SOURCE
    }
}
