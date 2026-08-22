package com.talan.finrag.service.impl;

import com.talan.finrag.dto.ChatMessageDto;
import com.talan.finrag.dto.ChatStreamEvent;
import com.talan.finrag.dto.ConversationDto;
import com.talan.finrag.dto.IngestionResponseDto;
import com.talan.finrag.dto.RagQueryResponseDto;
import com.talan.finrag.entity.ChatMessage;
import com.talan.finrag.entity.Conversation;
import com.talan.finrag.entity.User;
import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.enums.MessageRole;
import com.talan.finrag.repository.ChatMessageRepository;
import com.talan.finrag.repository.ConversationRepository;
import com.talan.finrag.repository.DocumentIngestionRepository;
import com.talan.finrag.security.CurrentUserService;
import com.talan.finrag.service.IConversationService;
import com.talan.finrag.service.IDocumentHistoryService;
import com.talan.finrag.service.IRagQueryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ConversationService implements IConversationService {

    private static final String DEFAULT_TITLE = "Nouvelle discussion";

    private final ConversationRepository conversationRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final DocumentIngestionRepository documentIngestionRepository;
    private final IRagQueryService ragQueryService;
    private final IDocumentHistoryService documentHistoryService;
    private final ConversationTitleService conversationTitleService;
    private final CurrentUserService currentUserService;
    private final TransactionTemplate transactionTemplate;

    @Override
    public ConversationDto create(String title) {
        User owner = currentUserService.requireCurrentUser();
        return createBlocking(title, owner);
    }

    @Override
    public List<ConversationDto> list() {
        Long userId = currentUserService.requireCurrentUserId();
        return listBlocking(userId);
    }

    @Override
    public void delete(UUID conversationId) {
        Long userId = currentUserService.requireCurrentUserId();
        transactionTemplate.executeWithoutResult(status -> {
            Conversation conversation = findOwnedConversation(conversationId, userId);
            chatMessageRepository.deleteByConversationId(conversationId);
            documentIngestionRepository.deleteByConversation_Id(conversationId);
            conversationRepository.delete(conversation);
            log.info("Conversation {} supprimée (userId={})", conversationId, userId);
        });
    }

    @Override
    public List<ChatMessageDto> getMessages(UUID conversationId) {
        Long userId = currentUserService.requireCurrentUserId();
        return getMessagesBlocking(conversationId, userId);
    }

    @Override
    public RagQueryResponseDto ask(UUID conversationId, String question) {
        Long userId = currentUserService.requireCurrentUserId();
        return askBlocking(conversationId, question, userId);
    }

    @Override
    public Flux<ChatStreamEvent> askStream(UUID conversationId, String question) {
        if (question == null || question.isBlank()) {
            return Flux.just(ChatStreamEvent.error("La question est vide"));
        }

        // Capturer l'auth sur le thread HTTP (avant le stream ASYNC)
        Long userId = currentUserService.requireCurrentUserId();
        String trimmedQuestion = question.trim();
        StringBuilder fullAnswer = new StringBuilder();

        return Mono.fromCallable(() -> saveUserMessage(conversationId, trimmedQuestion, userId))
                .subscribeOn(Schedulers.boundedElastic())
                .flatMapMany(conversationIdSaved -> ragQueryService.askStream(trimmedQuestion, conversationIdSaved)
                        .doOnNext(event -> {
                            if ("token".equals(event.type()) && event.text() != null) {
                                fullAnswer.append(event.text());
                            }
                        })
                        .concatWith(Mono.fromCallable(() -> {
                                    saveAssistantMessage(conversationIdSaved, fullAnswer.toString());
                                    maybeUpdateTitleWithLlm(conversationIdSaved, trimmedQuestion, userId);
                                    return ChatStreamEvent.done();
                                })
                                .subscribeOn(Schedulers.boundedElastic())
                                .flux())
                )
                .onErrorResume(error -> Flux.just(
                        ChatStreamEvent.error(error.getMessage() != null ? error.getMessage() : "Erreur chat")
                ));
    }

    private UUID saveUserMessage(UUID conversationId, String question, Long userId) {
        return transactionTemplate.execute(status -> {
            Conversation conversation = findOwnedConversation(conversationId, userId);
            chatMessageRepository.save(
                    ChatMessage.builder()
                            .conversation(conversation)
                            .role(MessageRole.USER)
                            .content(question)
                            .createdAt(Instant.now())
                            .build()
            );
            return conversation.getId();
        });
    }

    private void saveAssistantMessage(UUID conversationId, String answer) {
        transactionTemplate.executeWithoutResult(status -> {
            Conversation conversation = conversationRepository.findById(conversationId)
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.NOT_FOUND,
                            "Conversation introuvable : " + conversationId
                    ));
            chatMessageRepository.save(
                    ChatMessage.builder()
                            .conversation(conversation)
                            .role(MessageRole.ASSISTANT)
                            .content(answer != null ? answer : "")
                            .createdAt(Instant.now())
                            .build()
            );
        });
    }

    private void maybeUpdateTitleWithLlm(UUID conversationId, String question, Long userId) {
        Boolean needsTitle = transactionTemplate.execute(status -> {
            Conversation managed = findOwnedConversation(conversationId, userId);
            return DEFAULT_TITLE.equals(managed.getTitle());
        });

        if (!Boolean.TRUE.equals(needsTitle)) {
            return;
        }

        String generated = conversationTitleService.generateFromQuestion(question);

        transactionTemplate.executeWithoutResult(status -> {
            Conversation managed = findOwnedConversation(conversationId, userId);
            if (!DEFAULT_TITLE.equals(managed.getTitle())) {
                return;
            }
            managed.setTitle(generated);
            conversationRepository.save(managed);
            log.info("Titre conversation {} mis a jour : {}", managed.getId(), generated);
        });
    }

    @Override
    public IngestionResponseDto upload(
            UUID conversationId,
            MultipartFile file,
            String strategy,
            Integer chunkSize,
            Integer overlap
    ) {
        Long userId = currentUserService.requireCurrentUserId();
        transactionTemplate.executeWithoutResult(status -> findOwnedConversation(conversationId, userId));

        String resolvedStrategy = (strategy == null || strategy.isBlank()) ? "TABLE_AWARE" : strategy;

        return documentHistoryService.ingest(
                file,
                DocumentType.REPORT,
                resolvedStrategy,
                chunkSize,
                overlap,
                conversationId
        );
    }

    private ConversationDto createBlocking(String title, User owner) {
        return transactionTemplate.execute(status -> {
            String resolvedTitle = (title == null || title.isBlank()) ? DEFAULT_TITLE : title.trim();
            Conversation conversation = conversationRepository.save(
                    Conversation.builder()
                            .title(resolvedTitle)
                            .createdAt(Instant.now())
                            .user(owner)
                            .build()
            );
            return toConversationDto(conversation);
        });
    }

    private List<ConversationDto> listBlocking(Long userId) {
        return transactionTemplate.execute(status ->
                conversationRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                        .map(this::toConversationDto)
                        .toList()
        );
    }

    private List<ChatMessageDto> getMessagesBlocking(UUID conversationId, Long userId) {
        return transactionTemplate.execute(status -> {
            findOwnedConversation(conversationId, userId);
            return chatMessageRepository.findByConversationIdOrderByCreatedAtAsc(conversationId).stream()
                    .map(this::toMessageDto)
                    .toList();
        });
    }

    private RagQueryResponseDto askBlocking(UUID conversationId, String question, Long userId) {
        if (question == null || question.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La question est vide");
        }

        String trimmedQuestion = question.trim();
        transactionTemplate.executeWithoutResult(status -> findOwnedConversation(conversationId, userId));

        RagQueryResponseDto response = ragQueryService.ask(trimmedQuestion, conversationId);

        transactionTemplate.executeWithoutResult(status -> {
            Conversation conversation = findOwnedConversation(conversationId, userId);
            chatMessageRepository.save(
                    ChatMessage.builder()
                            .conversation(conversation)
                            .role(MessageRole.USER)
                            .content(trimmedQuestion)
                            .createdAt(Instant.now())
                            .build()
            );
            chatMessageRepository.save(
                    ChatMessage.builder()
                            .conversation(conversation)
                            .role(MessageRole.ASSISTANT)
                            .content(response.answer() != null ? response.answer() : "")
                            .createdAt(Instant.now())
                            .build()
            );
        });

        maybeUpdateTitleWithLlm(conversationId, trimmedQuestion, userId);
        return response;
    }

    private Conversation findOwnedConversation(UUID conversationId, Long userId) {
        return conversationRepository.findByIdAndUserId(conversationId, userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Conversation introuvable : " + conversationId
                ));
    }

    private ConversationDto toConversationDto(Conversation conversation) {
        return new ConversationDto(
                conversation.getId(),
                conversation.getTitle(),
                conversation.getCreatedAt()
        );
    }

    private ChatMessageDto toMessageDto(ChatMessage message) {
        return new ChatMessageDto(
                message.getId(),
                message.getRole().name().toLowerCase(),
                message.getContent(),
                message.getCreatedAt()
        );
    }
}
