package com.talan.finrag.service;

import com.talan.finrag.dto.ChatConversationDto;
import com.talan.finrag.dto.ChatMessageDto;
import com.talan.finrag.dto.ReportAnswerResponseDto;
import com.talan.finrag.dto.SearchHistoryItemDto;

import java.util.List;

public interface IChatSessionService {

    ChatConversationDto createConversation(String title);

    ChatConversationDto getConversation(Long conversationId);

    List<ChatConversationDto> getConversations();

    List<ChatMessageDto> getMessages(Long conversationId);

    void appendUserMessage(Long conversationId, String question, Integer topK);

    void appendAssistantMessage(Long conversationId, ReportAnswerResponseDto response, Integer topK);

    List<SearchHistoryItemDto> getRecentExchanges(Long conversationId, int limit);

    void updateConversationTitleFromQuestion(Long conversationId, String question);

    ChatConversationDto attachReport(Long conversationId, String reportIngestionKey, String reportDocumentName);

    void deleteConversation(Long conversationId);
}
