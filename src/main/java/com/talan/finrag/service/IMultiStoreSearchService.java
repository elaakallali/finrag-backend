package com.talan.finrag.service;

import com.talan.finrag.dto.SearchResultDto;

import java.util.List;
import java.util.UUID;

public interface IMultiStoreSearchService {

    /** Ancien comportement : tous les reports + toutes les regulations. */
    List<SearchResultDto> searchAll(String query, int topK);

    /**
     * Chat conversation :
     * - regulations = tout le store
     * - reports = uniquement cette conversation
     */
    List<SearchResultDto> searchForConversation(String query, int topK, UUID conversationId);
}