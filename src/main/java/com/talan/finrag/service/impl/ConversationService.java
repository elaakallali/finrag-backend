package com.talan.finrag.service.impl;

import com.talan.finrag.dto.ChatMessageDto;
import com.talan.finrag.dto.ConversationHistoryDto;
import com.talan.finrag.repository.ConversationRepository;
import com.talan.finrag.service.IConversationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ConversationService implements IConversationService {

    private final ConversationRepository conversationRepository;

    @Override
    public UUID getOrCreateForDocument(UUID conversationId, String documentName) {
        UUID id = conversationId;
        if (id == null) {
            id = conversationRepository.createConversation();
        } else if (!conversationRepository.exists(id)) {
            throw new IllegalArgumentException("Conversation introuvable : " + id);
        }
        conversationRepository.addDocument(id, documentName);
        return id;
    }

    @Override
    public List<ChatMessageDto> getHistory(UUID conversationId) {
        return conversationRepository.getMessages(conversationId);
    }

    @Override
    public void appendMessage(UUID conversationId, String role, String content) {
        conversationRepository.addMessage(conversationId, role, content);
    }

    @Override
    public ConversationHistoryDto getConversation(UUID conversationId) {
        List<String> documents = conversationRepository.getDocuments(conversationId);
        List<ChatMessageDto> messages = conversationRepository.getMessages(conversationId);
        return new ConversationHistoryDto(conversationId, documents, messages);
    }
}
