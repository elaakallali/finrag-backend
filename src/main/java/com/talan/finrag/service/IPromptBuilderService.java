package com.talan.finrag.service;

import com.talan.finrag.dto.SearchResultDto;
import org.springframework.ai.chat.prompt.Prompt;

import java.util.List;

public interface IPromptBuilderService {

    /**
     * Assemble le contexte (chunks + sources + scores, déjà fusionnés/triés) et la question
     * dans un prompt structuré, prêt à être soumis à un ChatModel.
     */
    Prompt buildPrompt(String question, List<SearchResultDto> context);
}
