package com.talan.finrag.service.impl;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.talan.finrag.dto.ChatConversationDto;
import com.talan.finrag.dto.ChatMessageDto;
import com.talan.finrag.dto.ReportAnswerResponseDto;
import com.talan.finrag.dto.ReportAnswerSourceDto;
import com.talan.finrag.dto.SearchHistoryItemDto;
import com.talan.finrag.model.ChatConversation;
import com.talan.finrag.model.ChatMessage;
import com.talan.finrag.repository.ChatSessionRepository;
import com.talan.finrag.service.IChatSessionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ChatSessionService implements IChatSessionService {

    private static final String DEFAULT_CONVERSATION_TITLE = "New chat";
    private static final TypeReference<List<ReportAnswerSourceDto>> SOURCES_TYPE = new TypeReference<>() {
    };

    private final ChatSessionRepository chatSessionRepository;
    private final ObjectMapper objectMapper;

    @Override
    public ChatConversationDto createConversation(String title) {
        ChatConversation conversation = chatSessionRepository.createConversation(
                title == null || title.isBlank() ? DEFAULT_CONVERSATION_TITLE : title.trim()
        );
        return toConversationDto(conversation);
    }

    @Override
    public ChatConversationDto getConversation(Long conversationId) {
        ensureConversationExists(conversationId);
        return toConversationDto(chatSessionRepository.findConversationById(conversationId));
    }

    @Override
    public List<ChatConversationDto> getConversations() {
        return chatSessionRepository.findAllConversations().stream()
                .map(this::toConversationDto)
                .toList();
    }

    @Override
    public List<ChatMessageDto> getMessages(Long conversationId) {
        ensureConversationExists(conversationId);
        return chatSessionRepository.findMessagesByConversation(conversationId).stream()
                .map(this::toMessageDto)
                .toList();
    }

    @Override
    public void appendUserMessage(Long conversationId, String question, Integer topK) {
        ensureConversationExists(conversationId);
        chatSessionRepository.createMessage(conversationId, "user", question, null, topK);
    }

    @Override
    public void appendAssistantMessage(Long conversationId, ReportAnswerResponseDto response, Integer topK) {
        ensureConversationExists(conversationId);
        try {
            chatSessionRepository.createMessage(
                    conversationId,
                    "assistant",
                    response.answer(),
                    objectMapper.writeValueAsString(response.sources()),
                    topK
            );
        }
        catch (Exception exception) {
            log.warn("Unable to persist assistant message for conversation {}", conversationId, exception);
        }
    }

    @Override
    public List<SearchHistoryItemDto> getRecentExchanges(Long conversationId, int limit) {
        ensureConversationExists(conversationId);

        List<ChatMessageDto> chronological = chatSessionRepository.findRecentMessages(conversationId, Math.max(1, limit * 2)).stream()
                .map(this::toMessageDto)
                .sorted(Comparator.comparing(ChatMessageDto::createdAt))
                .toList();

        List<SearchHistoryItemDto> exchanges = new ArrayList<>();
        ChatMessageDto pendingUser = null;

        for (ChatMessageDto message : chronological) {
            if ("user".equalsIgnoreCase(message.role())) {
                pendingUser = message;
                continue;
            }

            if (pendingUser != null && "assistant".equalsIgnoreCase(message.role())) {
                exchanges.add(new SearchHistoryItemDto(
                        message.id(),
                        pendingUser.content(),
                        message.content(),
                        message.sources() == null ? List.of() : message.sources(),
                        message.topK(),
                        message.createdAt()
                ));
                pendingUser = null;
            }
        }

        if (exchanges.size() <= limit) {
            return exchanges;
        }

        return exchanges.subList(exchanges.size() - limit, exchanges.size());
    }

    @Override
    public void updateConversationTitleFromQuestion(Long conversationId, String question) {
        ensureConversationExists(conversationId);

        ChatConversationDto conversation = getConversation(conversationId);

        if (conversation == null) {
            return;
        }

        String currentTitle = conversation.title();
        if (currentTitle != null
                && !currentTitle.isBlank()
                && !DEFAULT_CONVERSATION_TITLE.equalsIgnoreCase(currentTitle)) {
            return;
        }

        String normalized = question == null ? DEFAULT_CONVERSATION_TITLE : question.trim();
        if (normalized.isBlank()) {
            normalized = DEFAULT_CONVERSATION_TITLE;
        }

        String title = normalized.length() > 70
                ? normalized.substring(0, 70).trim() + "..."
                : normalized;

        chatSessionRepository.updateConversationTitle(conversationId, title);
    }

    @Override
    public ChatConversationDto attachReport(Long conversationId, String reportIngestionKey, String reportDocumentName) {
        ensureConversationExists(conversationId);
        ChatConversation conversation = chatSessionRepository.updateConversationReport(
                conversationId,
                reportIngestionKey,
                reportDocumentName
        );
        return toConversationDto(conversation);
    }

    @Override
    public void deleteConversation(Long conversationId) {
        ensureConversationExists(conversationId);
        chatSessionRepository.deleteConversation(conversationId);
    }

    private void ensureConversationExists(Long conversationId) {
        if (conversationId == null || !chatSessionRepository.conversationExists(conversationId)) {
            throw new IllegalArgumentException("Conversation not found: " + conversationId);
        }
    }

    private ChatConversationDto toConversationDto(ChatConversation conversation) {
        return new ChatConversationDto(
                conversation.id(),
                conversation.title(),
                conversation.lastMessagePreview(),
                conversation.reportIngestionKey(),
                conversation.reportDocumentName(),
                conversation.createdAt(),
                conversation.updatedAt()
        );
    }

    private ChatMessageDto toMessageDto(ChatMessage message) {
        return new ChatMessageDto(
                message.id(),
                message.conversationId(),
                message.role(),
                message.content(),
                readSources(message.sourcesJson()),
                message.topK(),
                message.createdAt()
        );
    }

    private List<ReportAnswerSourceDto> readSources(String sourcesJson) {
        if (sourcesJson == null || sourcesJson.isBlank()) {
            return List.of();
        }

        try {
            return objectMapper.readValue(sourcesJson, SOURCES_TYPE);
        }
        catch (Exception exception) {
            log.warn("Unable to deserialize chat message sources", exception);
            return List.of();
        }
    }
}
