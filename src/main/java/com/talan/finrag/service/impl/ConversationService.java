package com.talan.finrag.service.impl;

import com.talan.finrag.dto.ChatMessageDto;
import com.talan.finrag.dto.ChatStreamEvent;
import com.talan.finrag.dto.ConversationDto;
import com.talan.finrag.dto.IngestionResponseDto;
import com.talan.finrag.dto.RagQueryResponseDto;
import com.talan.finrag.entity.ChatMessage;
import com.talan.finrag.entity.Conversation;
import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.enums.MessageRole;
import com.talan.finrag.repository.ChatMessageRepository;
import com.talan.finrag.repository.ConversationRepository;
import com.talan.finrag.service.IConversationService;
import com.talan.finrag.service.IDocumentHistoryService;
import com.talan.finrag.service.IRagQueryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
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
    private final IRagQueryService ragQueryService;
    private final IDocumentHistoryService documentHistoryService;
    private final ConversationTitleService conversationTitleService;

    @Override
    public Mono<ConversationDto> create(String title) {
        return Mono.fromCallable(() -> createBlocking(title))
                .subscribeOn(Schedulers.boundedElastic());
    }

    @Override
    public Flux<ConversationDto> list() {
        // Liste reactive pour le front : chaque DTO contient le title actuel (defaut ou Ollama)
        return Mono.fromCallable(this::listBlocking)
                .subscribeOn(Schedulers.boundedElastic())
                .flatMapMany(Flux::fromIterable);
    }

    @Override
    public Flux<ChatMessageDto> getMessages(UUID conversationId) {
        return Mono.fromCallable(() -> getMessagesBlocking(conversationId))
                .subscribeOn(Schedulers.boundedElastic())
                .flatMapMany(Flux::fromIterable);
    }

    @Override
    public Mono<RagQueryResponseDto> ask(UUID conversationId, String question) {
        return Mono.fromCallable(() -> askBlocking(conversationId, question))
                .subscribeOn(Schedulers.boundedElastic());
    }

    @Override
    public Flux<ChatStreamEvent> askStream(UUID conversationId, String question) {
        if (question == null || question.isBlank()) {
            return Flux.just(ChatStreamEvent.error("La question est vide"));
        }

        String trimmedQuestion = question.trim();
        StringBuilder fullAnswer = new StringBuilder();

        return Mono.fromCallable(() -> saveUserMessage(conversationId, trimmedQuestion))
                .subscribeOn(Schedulers.boundedElastic())
                .flatMapMany(conversation -> ragQueryService.askStream(trimmedQuestion, conversationId)
                        .doOnNext(event -> {
                            if ("token".equals(event.type()) && event.text() != null) {
                                fullAnswer.append(event.text());
                            }
                        })
                        // Apres le stream RAG : sauver la reponse, generer le titre, puis envoyer "done"
                        .concatWith(Mono.fromCallable(() -> {
                                    saveAssistantMessage(conversation, fullAnswer.toString());
                                    // Titre Ollama UNIQUEMENT si encore "Nouvelle discussion"
                                    maybeUpdateTitleWithLlm(conversation, trimmedQuestion);
                                    return ChatStreamEvent.done();
                                })
                                .subscribeOn(Schedulers.boundedElastic())
                                .flux())
                )
                .onErrorResume(error -> Flux.just(
                        ChatStreamEvent.error(error.getMessage() != null ? error.getMessage() : "Erreur chat")
                ));
    }

    @Transactional
    protected Conversation saveUserMessage(UUID conversationId, String question) {
        Conversation conversation = findConversation(conversationId);
        chatMessageRepository.save(
                ChatMessage.builder()
                        .conversation(conversation)
                        .role(MessageRole.USER)
                        .content(question)
                        .createdAt(Instant.now())
                        .build()
        );
        return conversation;
    }

    @Transactional
    protected void saveAssistantMessage(Conversation conversation, String answer) {
        chatMessageRepository.save(
                ChatMessage.builder()
                        .conversation(conversation)
                        .role(MessageRole.ASSISTANT)
                        .content(answer != null ? answer : "")
                        .createdAt(Instant.now())
                        .build()
        );
    }

    /**
     * Met a jour le titre via Ollama si (et seulement si) il vaut encore DEFAULT_TITLE.
     * Ainsi la 2e, 3e… question ne regenere pas le titre.
     */
    @Transactional
    protected void maybeUpdateTitleWithLlm(Conversation conversation, String question) {
        Conversation managed = findConversation(conversation.getId());

        // Deja un vrai titre → on ne touche a rien
        if (!DEFAULT_TITLE.equals(managed.getTitle())) {
            return;
        }

        // Appel Ollama + nettoyage (voir ConversationTitleService)
        String generated = conversationTitleService.generateFromQuestion(question);
        managed.setTitle(generated);
        conversationRepository.save(managed);
        log.info("Titre conversation {} mis a jour : {}", managed.getId(), generated);
    }

    @Override
    public IngestionResponseDto upload(
            UUID conversationId,
            MultipartFile file,
            String strategy,
            Integer chunkSize,
            Integer overlap
    ) {
        findConversation(conversationId);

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

    @Transactional
    protected ConversationDto createBlocking(String title) {
        String resolvedTitle = (title == null || title.isBlank()) ? DEFAULT_TITLE : title.trim();

        Conversation conversation = conversationRepository.save(
                Conversation.builder()
                        .title(resolvedTitle)
                        .createdAt(Instant.now())
                        .build()
        );

        return toConversationDto(conversation);
    }

    /** Lit toutes les conversations en base (titre inclus) pour la sidebar. */
    @Transactional(readOnly = true)
    protected List<ConversationDto> listBlocking() {
        return conversationRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(this::toConversationDto)
                .toList();
    }

    @Transactional(readOnly = true)
    protected List<ChatMessageDto> getMessagesBlocking(UUID conversationId) {
        findConversation(conversationId);
        return chatMessageRepository.findByConversationIdOrderByCreatedAtAsc(conversationId).stream()
                .map(this::toMessageDto)
                .toList();
    }

    @Transactional
    protected RagQueryResponseDto askBlocking(UUID conversationId, String question) {
        Conversation conversation = findConversation(conversationId);

        if (question == null || question.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La question est vide");
        }

        String trimmedQuestion = question.trim();
        RagQueryResponseDto response = ragQueryService.ask(trimmedQuestion, conversationId);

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

        // Meme logique titre pour l'API non-stream (POST /ask)
        maybeUpdateTitleWithLlm(conversation, trimmedQuestion);

        return response;
    }

    private Conversation findConversation(UUID conversationId) {
        return conversationRepository.findById(conversationId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Conversation introuvable : " + conversationId
                ));
    }

    /** Mapping entite → DTO : c'est ce title que la sidebar affiche. */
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
