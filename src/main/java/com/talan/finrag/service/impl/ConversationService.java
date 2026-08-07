package com.talan.finrag.service.impl;

import com.talan.finrag.dto.ChatMessageDto;
import com.talan.finrag.dto.ConversationHistoryDto;
import com.talan.finrag.dto.ConversationSummaryDto;
import com.talan.finrag.entity.Conversation;
import com.talan.finrag.entity.ConversationDocument;
import com.talan.finrag.entity.ConversationMessage;
import com.talan.finrag.repository.ConversationDocumentRepository;
import com.talan.finrag.repository.ConversationMessageRepository;
import com.talan.finrag.repository.ConversationRepository;
import com.talan.finrag.service.IConversationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ConversationService implements IConversationService {

    private final ConversationRepository conversationRepository;
    private final ConversationDocumentRepository conversationDocumentRepository;
    private final ConversationMessageRepository conversationMessageRepository;

    @Override
    @Transactional
    public UUID getOrCreateForDocument(UUID conversationId, String documentName) {
        Conversation conversation;
        if (conversationId == null) {
            conversation = conversationRepository.save(new Conversation());
        } else if (conversationRepository.existsById(conversationId)) {
            conversation = conversationRepository.getReferenceById(conversationId);
        } else {
            throw new IllegalArgumentException("Conversation introuvable : " + conversationId);
        }
        conversationDocumentRepository.save(new ConversationDocument(conversation, documentName));
        return conversation.getId();
    }

    @Override
    public List<ChatMessageDto> getHistory(UUID conversationId) {
        return toChatMessageDtos(conversationMessageRepository.findByConversationIdOrderById(conversationId));
    }

    @Override
    @Transactional
    public void appendMessage(UUID conversationId, String role, String content) {
        Conversation conversation = conversationRepository.getReferenceById(conversationId);
        conversationMessageRepository.save(new ConversationMessage(conversation, role, content));
    }

    @Override
    public ConversationHistoryDto getConversation(UUID conversationId) {
        List<String> documents = conversationDocumentRepository.findByConversationIdOrderByAddedAt(conversationId)
                .stream()
                .map(ConversationDocument::getDocumentName)
                .toList();
        List<ChatMessageDto> messages = toChatMessageDtos(
                conversationMessageRepository.findByConversationIdOrderById(conversationId));
        return new ConversationHistoryDto(conversationId, documents, messages);
    }

    @Override
    public List<ConversationSummaryDto> listConversations() {
        return conversationRepository.findAllByOrderByCreatedAtDesc()
                .stream()
                .map(conversation -> {
                    UUID id = conversation.getId();
                    List<String> documents = conversationDocumentRepository.findByConversationIdOrderByAddedAt(id)
                            .stream()
                            .map(ConversationDocument::getDocumentName)
                            .toList();
                    String preview = conversationMessageRepository
                            .findFirstByConversationIdAndRoleOrderById(id, "user")
                            .map(ConversationMessage::getContent)
                            .orElse(null);
                    return new ConversationSummaryDto(id, conversation.getCreatedAt(), documents, preview);
                })
                .toList();
    }

    private List<ChatMessageDto> toChatMessageDtos(List<ConversationMessage> messages) {
        return messages.stream()
                .map(m -> new ChatMessageDto(m.getRole(), m.getContent(), m.getCreatedAt()))
                .toList();
    }
}
