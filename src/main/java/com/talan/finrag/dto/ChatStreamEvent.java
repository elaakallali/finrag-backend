package com.talan.finrag.dto;

import java.util.List;

/**
 * Un evenement SSE envoye au front pendant le chat.
 * Le champ "type" dit au front comment interpreter le message.
 */
public record ChatStreamEvent(
        String type,              // "token" | "sources" | "done" | "error"
        String text,              // texte (token / erreur) — peut etre null
        List<SourceDto> sources   // sources RAG — peut etre null
) {
    public static ChatStreamEvent token(String text) {
        return new ChatStreamEvent("token", text, null);
    }

    public static ChatStreamEvent sources(List<SourceDto> sources) {
        return new ChatStreamEvent("sources", null, sources);
    }

    public static ChatStreamEvent done() {
        return new ChatStreamEvent("done", null, null);
    }

    public static ChatStreamEvent error(String message) {
        return new ChatStreamEvent("error", message, null);
    }
}