package com.talan.finrag.service.impl;

import com.talan.finrag.dto.IngestionJobStatusDto;
import com.talan.finrag.enums.IngestionStep;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

// Suivi en mémoire de l'avancement des jobs d'ingestion asynchrones. Volontairement non persisté :
// la progression est éphémère (un redémarrage backend perd les jobs en cours, ce qui est acceptable
// pour un outil d'administration interne).
@Component
public class IngestionJobRegistry {

    private final Map<String, IngestionJobStatusDto> jobs = new ConcurrentHashMap<>();

    public String create(String documentName) {
        String jobId = UUID.randomUUID().toString();
        jobs.put(jobId, new IngestionJobStatusDto(jobId, documentName, IngestionStep.QUEUED, false, null, null, Instant.now()));
        return jobId;
    }

    public void updateStep(String jobId, IngestionStep step) {
        jobs.computeIfPresent(jobId, (id, current) ->
                new IngestionJobStatusDto(id, current.documentName(), step, false, null, current.historyId(), Instant.now()));
    }

    // Le step reste celui en cours au moment de l'échec (utile pour afficher quelle étape a échoué),
    // seul le drapeau `failed` change.
    public void fail(String jobId, String errorMessage) {
        jobs.computeIfPresent(jobId, (id, current) ->
                new IngestionJobStatusDto(id, current.documentName(), current.step(), true, errorMessage, current.historyId(), Instant.now()));
    }

    public void complete(String jobId, Long historyId) {
        jobs.computeIfPresent(jobId, (id, current) ->
                new IngestionJobStatusDto(id, current.documentName(), IngestionStep.DONE, false, null, historyId, Instant.now()));
    }

    public Optional<IngestionJobStatusDto> get(String jobId) {
        return Optional.ofNullable(jobs.get(jobId));
    }
}
