package com.talan.finrag.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

/**
 * Genere un titre court de conversation via Ollama (ChatClient Spring AI).
 * Appele uniquement quand le titre est encore "Nouvelle discussion".
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ConversationTitleService {

    /** Longueur max du titre stocke en base / affiche dans la sidebar. */
    private static final int MAX_TITLE_LENGTH = 60;

    /** Builder Spring AI : pointe vers le modele Ollama configure dans application.yml. */
    private final ChatClient.Builder chatClientBuilder;

    /**
     * Demande a Ollama un titre a partir de la 1re question utilisateur.
     * En cas d'echec (Ollama down, timeout…) → fallback = debut de la question.
     */
    public String generateFromQuestion(String question) {
        if (question == null || question.isBlank()) {
            return "Nouvelle discussion";
        }

        try {
            // Appel synchrone au LLM : prompt = consignes + question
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
                    .content(); // texte brut renvoye par Ollama

            // Nettoyage (guillemets, longueur…) avant persistance
            return cleanTitle(raw, question);
        } catch (Exception e) {
            log.warn("Generation de titre Ollama echouee, fallback sur la question : {}", e.getMessage());
            return fallbackFromQuestion(question);
        }
    }

    /** Normalise la reponse du modele (1re ligne, sans guillemets, tronquee). */
    private String cleanTitle(String raw, String question) {
        if (raw == null || raw.isBlank()) {
            return fallbackFromQuestion(question);
        }

        // Parfois le modele renvoie plusieurs lignes → on garde la 1re non vide
        String title = raw.lines()
                .map(String::trim)
                .filter(line -> !line.isBlank())
                .findFirst()
                .orElse(question.trim());

        title = title.replace("\"", "").replace("«", "").replace("»", "").trim();
        if (title.endsWith(".")) {
            title = title.trim();
        }

        if (title.length() > MAX_TITLE_LENGTH) {
            title = title.substring(0, MAX_TITLE_LENGTH).trim();
        }

        return title.isBlank() ? fallbackFromQuestion(question) : title;
    }

    /** Si Ollama echoue : utilise la question tronquee comme titre. */
    private String fallbackFromQuestion(String question) {
        String text = question.trim().replaceAll("\\s+", " ");
        if (text.length() <= MAX_TITLE_LENGTH) {
            return text;
        }
        return text.substring(0, MAX_TITLE_LENGTH).trim() + "…";
    }
}
