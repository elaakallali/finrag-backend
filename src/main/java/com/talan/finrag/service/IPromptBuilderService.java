package com.talan.finrag.service;

import com.talan.finrag.dto.SearchResultDto;
import org.springframework.ai.chat.prompt.Prompt;

import java.util.List;

public interface IPromptBuilderService {

    /**
     * Assemble deux contextes séparés (extraits du rapport financier, règles réglementaires) et
     * la question dans un prompt structuré, prêt à être soumis à un ChatModel. Garder les deux
     * sources dans des sections distinctes évite au LLM de confondre une donnée du rapport avec
     * une règle réglementaire à appliquer.
     */
    Prompt buildPrompt(String question, List<SearchResultDto> reportResults, List<SearchResultDto> regulationResults);
}