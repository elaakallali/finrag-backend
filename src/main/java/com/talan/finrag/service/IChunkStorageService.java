package com.talan.finrag.service;

import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.model.Chunk;
import org.springframework.ai.vectorstore.VectorStore;

import java.util.List;
import java.util.Map;

public interface IChunkStorageService {

    List<Chunk> store(List<Chunk> chunks, List<Integer> pages, String document, DocumentType documentType);

    /**
     * Variante permettant de cibler un VectorStore arbitraire (ex. l'index dédié au benchmark)
     * plutôt que ceux routés par DocumentType, avec des métadonnées additionnelles.
     */
    List<Chunk> store(List<Chunk> chunks, VectorStore targetStore, String document, Map<String, Object> extraMetadata);

    /**
     * Supprime tous les chunks vectorisés d'un document (identifié par son nom de fichier) dans le
     * vector store correspondant au type de document. Retourne le nombre de chunks supprimés.
     */
    int deleteByDocument(String document, DocumentType documentType);
}
