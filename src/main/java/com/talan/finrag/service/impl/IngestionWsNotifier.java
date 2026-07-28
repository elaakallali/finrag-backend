package com.talan.finrag.service.impl;

import com.talan.finrag.dto.IngestionProgressDto;
import com.talan.finrag.entity.DocumentIngestion;
import com.talan.finrag.repository.DocumentIngestionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionSubscribeEvent;

import java.util.UUID;

/**
 * Pousse le statut d'ingestion vers les abonnes STOMP.
 * A chaque abonnement /topic/ingestion/{id}, envoie un snapshot depuis la DB
 * pour synchroniser l'UI meme si des publish ont ete rates pendant la connexion.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class IngestionWsNotifier {

    public static final String TOPIC_PREFIX = "/topic/ingestion/";

    private final SimpMessagingTemplate messagingTemplate;
    private final DocumentIngestionRepository ingestionRepository;

    public void publish(DocumentIngestion ingestion) {//pour préparer le message à envoyer au front
        publish(new IngestionProgressDto(
                ingestion.getId(),
                ingestion.getStatus(),
                ingestion.getCurrentStep(),
                ingestion.getErrorMessage()
        ));
    }

    public void publish(IngestionProgressDto progress) {//pour envoyer le message au front
        if (progress == null || progress.id() == null) {
            return;
        }
        String destination = TOPIC_PREFIX + progress.id();
        messagingTemplate.convertAndSend(destination, progress);
        log.debug("[WS] Progress envoye | id={} | status={} | step={}",
                progress.id(), progress.status(), progress.currentStep());
    }

    /** Snapshot immediat a l'abonnement (evite l'UI bloquee sur "upload"). */
    @EventListener
    public void onSubscribe(SessionSubscribeEvent event) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(event.getMessage());
        String destination = accessor.getDestination();
        if (destination == null || !destination.startsWith(TOPIC_PREFIX)) {
            return;
        }

        String idPart = destination.substring(TOPIC_PREFIX.length());
        try {
            UUID id = UUID.fromString(idPart);
            ingestionRepository.findById(id).ifPresentOrElse(
                    ingestion -> {
                        publish(ingestion);
                        log.info("[WS] Snapshot envoye a l'abonnement | id={} | status={} | step={}",
                                id, ingestion.getStatus(), ingestion.getCurrentStep());
                    },
                    () -> log.warn("[WS] Snapshot ignore : ingestion introuvable {}", id)
            );
        } catch (IllegalArgumentException e) {
            log.warn("[WS] Abonnement ignore (id invalide) : {}", destination);
        } catch (Exception e) {
            log.warn("[WS] Impossible d'envoyer le snapshot pour {} : {}", destination, e.getMessage());
        }
    }
}
