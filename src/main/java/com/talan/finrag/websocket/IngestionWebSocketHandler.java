package com.talan.finrag.websocket;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.talan.finrag.dto.IngestionJobStatusDto;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Pousse le statut d'un job d'ingestion vers le navigateur dès qu'il change, à la place du
 * polling REST. Une seule session par jobId : suffisant pour un outil admin interne (pas
 * besoin de gérer plusieurs onglets sur le même job).
 */
@Slf4j
@Component
public class IngestionWebSocketHandler extends TextWebSocketHandler {

    private final Map<String, WebSocketSession> sessions = new ConcurrentHashMap<>();
    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        String jobId = extractJobId(session);
        sessions.put(jobId, session);
        log.info("WebSocket connecté pour le job {}", jobId);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        sessions.values().remove(session);
    }

    public void send(String jobId, IngestionJobStatusDto statusDto) {
        WebSocketSession session = sessions.get(jobId);
        if (session == null || !session.isOpen()) {
            return;
        }
        try {
            session.sendMessage(new TextMessage(objectMapper.writeValueAsString(statusDto)));
        } catch (IOException e) {
            log.warn("Échec d'envoi du statut WebSocket pour le job {} : {}", jobId, e.getMessage());
        }
    }

    // L'URL de connexion est de la forme ".../ws/ingestion/<jobId>" : le jobId est le
    // dernier segment du chemin.
    private String extractJobId(WebSocketSession session) {
        String path = session.getUri().getPath();
        String[] parts = path.split("/");
        return parts[parts.length - 1];
    }
}
