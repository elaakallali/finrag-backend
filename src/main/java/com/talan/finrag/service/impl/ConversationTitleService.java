package com.talan.finrag.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

/**
 * Genere un titre court de conversation via Ollama (ChatClient).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ConversationTitleService {

    private static final int MAX_TITLE_LENGTH = 60;

    private final ChatClient.Builder chatClientBuilder;

    public String generateFromQuestion(String question) {
        if (question == null || question.isBlank()) {
            return "Nouvelle discussion";
        }

        try {
            String raw = chatClientBuilder.build()
                    .prompt()
                    .user("""
                            Genere un titre court pour une discussion RAG.
                            Regles:
                            - maximum 6 mots
                            - en francais
                            - sans guillemets
                            - sans point final
                            - reponds UNIQUEMENT avec le titre

                            Question de l'utilisateur:
                            %s
                            """.formatted(question.trim()))
                    .call()
                    .content();

            return cleanTitle(raw, question);
        } catch (Exception e) {
            log.warn("Generation de titre Ollama echouee, fallback sur la question : {}", e.getMessage());
            return fallbackFromQuestion(question);
        }
    }

    private String cleanTitle(String raw, String question) {
        if (raw == null || raw.isBlank()) {
            return fallbackFromQuestion(question);
        }

        String title = raw.lines()
                .map(String::trim)
                .filter(line -> !line.isBlank())
                .findFirst()
                .orElse(question.trim());

        title = title.replace("\"", "").replace("«", "").replace("»", "").trim();
        if (title.endsWith(".")) {
            title = title.substring(0, title.length() - 1).trim();
        }

        if (title.length() > MAX_TITLE_LENGTH) {
            title = title.substring(0, MAX_TITLE_LENGTH).trim();
        }

        return title.isBlank() ? fallbackFromQuestion(question) : title;
    }

    private String fallbackFromQuestion(String question) {
        String text = question.trim().replaceAll("\\s+", " ");
        if (text.length() <= MAX_TITLE_LENGTH) {
            return text;
        }
        return text.substring(0, MAX_TITLE_LENGTH).trim() + "…";
    }
}
