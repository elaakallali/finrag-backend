package com.talan.finrag.service.impl;

import com.talan.finrag.dto.ChatMessageDto;
import com.talan.finrag.dto.SearchResultDto;
import com.talan.finrag.enums.DocumentType;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.prompt.Prompt;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class PromptBuilderServiceTest {

    private final PromptBuilderService promptBuilderService = new PromptBuilderService();

    @Test
    void buildPrompt_separatesReportAndRegulationIntoDistinctSections() {
        SearchResultDto reportChunk = new SearchResultDto(
                "Résultat net de l'exercice : 10 109 969 €",
                Map.of("filename", "fin-reports.pdf", "page", 2),
                0.91,
                DocumentType.REPORT
        );
        SearchResultDto regulationChunk = new SearchResultDto(
                "Article 12 : les sociétés doivent publier leur résultat net annuel.",
                Map.of("filename", "fin-regulation.pdf", "page", 7),
                0.65,
                DocumentType.REGULATION
        );

        Prompt prompt = promptBuilderService.buildPrompt(
                "Quel est le résultat net de l'exercice 2025 ?",
                List.of(reportChunk),
                List.of(regulationChunk),
                List.of()
        );

        String contents = prompt.getContents();
        assertThat(contents).contains("Quel est le résultat net de l'exercice 2025 ?");
        assertThat(contents).contains("Extraits du rapport financier");
        assertThat(contents).contains("10 109 969 €");
        assertThat(contents).contains("fin-reports.pdf");
        assertThat(contents).contains("page 2");
        assertThat(contents).contains("Règles et textes réglementaires");
        assertThat(contents).contains("Article 12");
        assertThat(contents).contains("fin-regulation.pdf");
        assertThat(contents).contains("page 7");
        assertThat(prompt.getSystemMessage().getText()).contains("Réponds en français");
    }

    @Test
    void buildPrompt_withEmptyLists_stillProducesAnAnswerablePrompt() {
        Prompt prompt = promptBuilderService.buildPrompt("Question sans contexte", List.of(), List.of(), List.of());

        assertThat(prompt.getContents()).contains("Aucun extrait pertinent trouvé dans les rapports");
        assertThat(prompt.getContents()).contains("Aucun extrait réglementaire pertinent");
        assertThat(prompt.getContents()).contains("Question sans contexte");
    }

    @Test
    void buildPrompt_withHistory_addsPriorTurnsAsMessagesBeforeTheQuestion() {
        List<ChatMessageDto> history = List.of(
                new ChatMessageDto("user", "Quel est le résultat net ?", Instant.now()),
                new ChatMessageDto("assistant", "713 591 €.", Instant.now())
        );

        Prompt prompt = promptBuilderService.buildPrompt("Et en 2024 ?", List.of(), List.of(), history);

        assertThat(prompt.getInstructions()).hasSize(4);
        assertThat(prompt.getInstructions().get(1)).isInstanceOf(UserMessage.class);
        assertThat(prompt.getInstructions().get(2)).isInstanceOf(AssistantMessage.class);
    }
}
