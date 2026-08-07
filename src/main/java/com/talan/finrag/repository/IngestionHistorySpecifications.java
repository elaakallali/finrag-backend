package com.talan.finrag.repository;

import com.talan.finrag.entity.IngestionHistory;
import org.springframework.data.jpa.domain.Specification;

/**
 * Filtre "recherche libre" pour {@link IngestionHistoryRepository#findAll(Specification, org.springframework.data.domain.Pageable)},
 * équivalent au ILIKE multi-colonnes fait à la main auparavant.
 */
public final class IngestionHistorySpecifications {

    private IngestionHistorySpecifications() {
    }

    public static Specification<IngestionHistory> matching(String search) {
        if (search == null || search.isBlank()) {
            return null;
        }
        String pattern = "%" + search.trim().toLowerCase() + "%";
        return (root, query, cb) -> cb.or(
                cb.like(cb.lower(root.get("documentName")), pattern),
                cb.like(cb.lower(root.get("regulationType")), pattern),
                cb.like(cb.lower(root.get("strategy")), pattern)
        );
    }
}
