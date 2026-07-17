package com.talan.finrag.repository.specification;

import com.talan.finrag.entity.DocumentIngestion;
import com.talan.finrag.enums.DocumentType;
import org.springframework.data.jpa.domain.Specification;

/**
 * Criteres de recherche JPA (Specification) pour DocumentIngestion.
 */
public final class DocumentIngestionSpecification {

    private DocumentIngestionSpecification() {
    }

    /**
     * Recherche par nom de fichier (contient, insensible a la casse).
     * Si name est vide, aucun filtre n'est applique.
     */
    public static Specification<DocumentIngestion> filenameContains(String name) {
        return (root, query, cb) -> {
            if (name == null || name.isBlank()) {
                return cb.conjunction();
            }
            String pattern = "%" + name.trim().toLowerCase() + "%";
            return cb.like(cb.lower(root.get("filename")), pattern);
        };
    }

    /** Filtre par type de document (report ou regulation). */
    public static Specification<DocumentIngestion> documentTypeIs(DocumentType documentType) {
        return (root, query, cb) -> cb.equal(root.get("documentType"), documentType);
    }
}
