package com.talan.finrag.controller;

import com.talan.finrag.dto.ConversationHistoryDto;
import com.talan.finrag.dto.ConversationSummaryDto;
import com.talan.finrag.service.IConversationService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.UUID;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class ConversationController {

    private final IConversationService conversationService;

    @GetMapping("/conversation")
    public Flux<ConversationSummaryDto> listConversations() {
        return Mono.fromCallable(conversationService::listConversations)
                .subscribeOn(Schedulers.boundedElastic())
                .flatMapMany(Flux::fromIterable);
    }

    @GetMapping("/conversation/{id}")
    public Mono<ConversationHistoryDto> getConversation(@PathVariable UUID id) {
        return Mono.fromCallable(() -> conversationService.getConversation(id))
                .subscribeOn(Schedulers.boundedElastic());
    }
}
