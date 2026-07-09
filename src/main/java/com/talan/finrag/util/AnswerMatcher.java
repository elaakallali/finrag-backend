package com.talan.finrag.util;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class AnswerMatcher {

    private static final Pattern NUMBER_PATTERN = Pattern.compile("\\d+");
    private static final double OUT_OF_SCOPE_SCORE_THRESHOLD = 0.62;

    private AnswerMatcher() {
    }

    public static boolean matches(String expectedAnswer, String retrievedContent, String expectedBehavior, double topScore) {
        if (expectedAnswer == null || expectedAnswer.isBlank()) {
            return false;
        }

        if ("out_of_scope".equalsIgnoreCase(expectedBehavior)) {
            return matchesOutOfScope(expectedAnswer, retrievedContent, topScore);
        }

        String normalizedExpected = normalize(expectedAnswer);
        String normalizedContent = normalize(retrievedContent);

        List<String> expectedNumbers = extractSignificantNumbers(expectedAnswer);
        if (!expectedNumbers.isEmpty()) {
            return expectedNumbers.stream().anyMatch(normalizedContent::contains);
        }

        if (normalizedContent.contains(normalizedExpected)) {
            return true;
        }

        return containsExpectedTokens(normalizedExpected, normalizedContent);
    }

    private static boolean matchesOutOfScope(String expectedAnswer, String retrievedContent, double topScore) {
        String normalizedExpected = normalize(expectedAnswer);
        String normalizedContent = normalize(retrievedContent);

        if (normalizedContent.contains(normalize("non disponible"))
                || normalizedContent.contains(normalize("information non"))) {
            return true;
        }

        return topScore < OUT_OF_SCOPE_SCORE_THRESHOLD;
    }

    private static boolean containsExpectedTokens(String normalizedExpected, String normalizedContent) {
        String[] tokens = normalizedExpected.split("\\s+");
        int matched = 0;
        for (String token : tokens) {
            if (token.length() >= 4 && normalizedContent.contains(token)) {
                matched++;
            }
        }
        return matched >= Math.max(1, tokens.length / 2);
    }

    private static List<String> extractSignificantNumbers(String text) {
        List<String> numbers = new ArrayList<>();
        Matcher matcher = NUMBER_PATTERN.matcher(text);
        while (matcher.find()) {
            String digits = matcher.group();
            if (digits.length() >= 3) {
                numbers.add(digits);
            }
        }
        return numbers;
    }

    private static String normalize(String value) {
        if (value == null) {
            return "";
        }

        String normalized = Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT);

        return normalized
                .replace("€", "")
                .replace("eur", "")
                .replaceAll("[^a-z0-9\\s]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }
}
