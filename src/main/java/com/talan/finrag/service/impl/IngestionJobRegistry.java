package com.talan.finrag.service.impl;

import com.talan.finrag.dto.IngestionJobStatusDto;
import com.talan.finrag.enums.IngestionStep;
import com.talan.finrag.websocket.IngestionWebSocketHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

// Suivi en mémoire de l'avancement des jobs d'ingestion asynchrones. Volontairement non persisté :
// la progression est éphémère (un redémarrage backend perd les jobs en cours, ce qui est acceptable
// pour un outil d'administration interne).
//
// Chaque changement d'état est aussi poussé au navigateur via IngestionWebSocketHandler, à la place
// du polling REST : dès qu'un job avance, le client le sait immédiatement (voir cette classe = le
// seul endroit où l'état d'un job change).
@Component
@RequiredArgsConstructor
public class IngestionJobRegistry {

    private final Map<String, IngestionJobStatusDto> jobs = new ConcurrentHashMap<>();
    private final IngestionWebSocketHandler ingestionWebSocketHandler;

    public String create(String documentName) {
        String jobId = UUID.randomUUID().toString();
        IngestionJobStatusDto status = new IngestionJobStatusDto(jobId, documentName, IngestionStep.QUEUED, false, null, null, Instant.now());
        jobs.put(jobId, status);
        ingestionWebSocketHandler.send(jobId, status);
        return jobId;
    }

    public void updateStep(String jobId, IngestionStep step) {
        push(jobId, jobs.computeIfPresent(jobId, (id, current) ->
                new IngestionJobStatusDto(id, current.documentName(), step, false, null, current.historyId(), Instant.now())));
    }

    // Le step reste celui en cours au moment de l'échec (utile pour afficher quelle étape a échoué),
    // seul le drapeau `failed` change.
    public void fail(String jobId, String errorMessage) {
        push(jobId, jobs.computeIfPresent(jobId, (id, current) ->
                new IngestionJobStatusDto(id, current.documentName(), current.step(), true, errorMessage, current.historyId(), Instant.now())));
    }

    public void complete(String jobId, Long historyId) {
        push(jobId, jobs.computeIfPresent(jobId, (id, current) ->
                new IngestionJobStatusDto(id, current.documentName(), IngestionStep.DONE, false, null, historyId, Instant.now())));
    }

    public Optional<IngestionJobStatusDto> get(String jobId) {
        return Optional.ofNullable(jobs.get(jobId));
    }

    private void push(String jobId, IngestionJobStatusDto status) {
        if (status != null) {
            ingestionWebSocketHandler.send(jobId, status);
        }
    }
}
