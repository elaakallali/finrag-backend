package com.talan.finrag.service.impl;

import com.talan.finrag.enums.DocumentType;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class VectorStoreRouter {

    private final Map<DocumentType, VectorStore> stores;

    public VectorStoreRouter(
            @Qualifier("reportVectorStore") VectorStore reportVectorStore,
            @Qualifier("regulationVectorStore") VectorStore regulationVectorStore
    ) {
        this.stores = Map.of(
                DocumentType.REPORT, reportVectorStore,
                DocumentType.REGULATION, regulationVectorStore
        );
    }

    public VectorStore get(DocumentType documentType) {
        return stores.get(documentType);
    }
}
