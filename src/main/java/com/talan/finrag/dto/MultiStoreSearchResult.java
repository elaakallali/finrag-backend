package com.talan.finrag.dto;

import java.util.List;
import java.util.stream.Stream;

/**
 * Résultats de recherche multi-store gardés dans deux listes séparées (pas de fusion) : le LLM
 * voit clairement ce qui vient du rapport financier (les chiffres à lire) et ce qui vient des
 * textes réglementaires (les règles à appliquer), sans mélange trompeur entre les deux.
 */
public record MultiStoreSearchResult(
        List<SearchResultDto> reportResults,
        List<SearchResultDto> regulationResults
)

{
    public List<SearchResultDto> allResults() {
        return Stream.concat(reportResults.stream(), regulationResults.stream()).toList();
    }
}
