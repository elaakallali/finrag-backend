package com.talan.finrag.service.impl;

import com.talan.finrag.dto.SearchResultDto;
import com.talan.finrag.service.IPromptBuilder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
public class PromptBuilder implements IPromptBuilder {

    @Override
    public String build(String question, List<SearchResultDto> chunks) {
        StringBuilder prompt = new StringBuilder();
        prompt.append("""
                Reponds en francais a la question en te basant UNIQUEMENT sur le contexte.
                Donne une reponse claire et directe (chiffres, faits, dates).
                Ne dis PAS que tu as besoin de plus d'informations si le contexte contient des elements utiles.
                Si une information precise manque vraiment, dis uniquement ce qui est present dans le contexte.

                Contexte:
                """);

        if (chunks.isEmpty()) {
            prompt.append("(aucun document pertinent trouve)\n");
        } else {
            for (int i = 0; i < chunks.size(); i++) {
                SearchResultDto chunk = chunks.get(i);
                prompt.append('[').append(i + 1).append("] ");
                prompt.append(filename(chunk)).append(" (").append(store(chunk)).append(") | ");
                prompt.append("score: ").append(formatScore(chunk.score())).append('\n');
                prompt.append(chunk.content()).append("\n\n");
            }
        }

        prompt.append("Question:\n").append(question);
        prompt.append("\n\nReponse:");
        return prompt.toString().trim();
    }

    private String filename(SearchResultDto chunk) {
        Map<String, Object> metadata = chunk.metadata() != null ? chunk.metadata() : Map.of();
        Object name = metadata.get("filename");
        if (name == null) {
            name = metadata.get("source");
        }
        return name != null ? name.toString() : "Document inconnu";
    }

    private String store(SearchResultDto chunk) {
        return chunk.store() != null ? chunk.store() : "inconnu";
    }

    private String formatScore(Double score) {
        return score == null ? "—" : String.format("%.2f", score);
    }
}
