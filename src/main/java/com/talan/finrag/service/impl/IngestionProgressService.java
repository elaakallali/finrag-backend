package com.talan.finrag.service.impl;

import com.talan.finrag.repository.DocumentIngestionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/** Met a jour l'etape courante d'une ingestion (lue par le polling). */
@Service
@RequiredArgsConstructor
public class IngestionProgressService {

    private final DocumentIngestionRepository ingestionRepository;

    @Transactional
    public void setStep(UUID ingestionId, String step) {
        if (ingestionId == null) {
            return;
        }
        ingestionRepository.findById(ingestionId).ifPresent(ingestion -> {
            ingestion.setCurrentStep(step);
            ingestionRepository.save(ingestion);
        });
    }
}
