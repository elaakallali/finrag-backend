package com.talan.finrag.service;

import com.talan.finrag.dto.ChatMessageDto;
import com.talan.finrag.dto.SearchResultDto;
import org.springframework.ai.chat.prompt.Prompt;

import java.util.List;

public interface IPromptBuilderService {

    /**
     * history contient les tours précédents de la conversation (question + réponse), dans
     * l'ordre chronologique. Vide pour la toute première question d'une conversation.
     */
    Prompt buildPrompt(String question, List<SearchResultDto> reportResults, List<SearchResultDto> regulationResults, List<ChatMessageDto> history);
}