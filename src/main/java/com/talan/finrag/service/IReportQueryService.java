package com.talan.finrag.service;

import org.springframework.http.codec.ServerSentEvent;
import reactor.core.publisher.Flux;

import java.util.UUID;

public interface IReportQueryService {

    /**
     * Flux de Server-Sent Events : des événements "token" (un fragment de réponse généré par le
     * LLM, à afficher au fur et à mesure), suivis d'un dernier événement "sources" (la liste des
     * extraits utilisés, encodée en JSON).
     */
    Flux<ServerSentEvent<String>> ask(String question, Integer topK, UUID conversationId);
}