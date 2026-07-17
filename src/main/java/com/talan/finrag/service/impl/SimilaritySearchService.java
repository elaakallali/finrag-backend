package com.talan.finrag.service.impl;

import com.talan.finrag.dto.SearchResultDto;
import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.service.IKeywordSearchService;
import com.talan.finrag.service.ISimilaritySearchService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.stream.Stream;

@Slf4j
@Service
@RequiredArgsConstructor
public class SimilaritySearchService implements ISimilaritySearchService {

    // fin_regulation contient du texte réglementaire générique qui, avec le petit modèle
    // d'embedding utilisé, obtient parfois un score cosinus élevé sur des questions purement
    // chiffrées (ex. "total de l'actif") sans jamais y répondre. Lui allouer le même quota que
    // fin_report (recherche à parts égales) évince alors le bon chunk du rapport financier hors
    // du contexte du LLM (vérifié empiriquement). fin_regulation ne reçoit donc qu'un complément
    // réduit, fin_report conserve tout le topK demandé.
    private static final int REGULATION_SUPPLEMENT_QUOTA = 3;

    // Avec un petit modèle d'embedding, le score cosinus entre chunks d'un même rapport financier
    // reste très plat (souvent <0.03 d'écart) : un chunk contenant littéralement les termes de la
    // question (ex. "chiffre d'affaires") peut se classer bien après le topK alors qu'aucun autre
    // chunk n'y répond réellement (vérifié empiriquement : rang 12-21 au lieu du top 10). La
    // recherche plein texte (mots-clés) rattrape ces chunks, ajoutés en complément s'ils ne sont
    // pas déjà remontés par la similarité vectorielle.
    private static final int KEYWORD_SUPPLEMENT_QUOTA = 5;

    private final VectorStoreRouter vectorStoreRouter;
    private final IKeywordSearchService keywordSearchService;

    @Override
    public List<SearchResultDto> search(String query, int topK, DocumentType documentType) {
        log.info("Recherche dans {} : '{}' (topK={})", documentType.getValue(), query, topK);

        SearchRequest request = SearchRequest.builder()
                .query(query)
                .topK(topK)
                .build();

        List<Document> results = vectorStoreRouter.get(documentType).similaritySearch(request);

        return results.stream()
                .map(document -> new SearchResultDto(
                        document.getText(),
                        document.getMetadata(),
                        document.getScore(),
                        documentType
                ))
                .toList();
    }

    @Override
    public List<SearchResultDto> searchAll(String query, int topK) {
        List<SearchResultDto> reportResults = search(query, topK, DocumentType.REPORT);
        List<SearchResultDto> regulationResults = search(query, REGULATION_SUPPLEMENT_QUOTA, DocumentType.REGULATION);

        List<SearchResultDto> vectorResults = Stream.concat(reportResults.stream(), regulationResults.stream())
                .sorted(Comparator.comparing(SearchResultDto::score, Comparator.nullsLast(Comparator.naturalOrder())).reversed())
                .toList();

        List<SearchResultDto> keywordResults = keywordSearchService.search(query, KEYWORD_SUPPLEMENT_QUOTA, DocumentType.REPORT);

        List<SearchResultDto> merged = new ArrayList<>(vectorResults);
        LinkedHashSet<String> seenContent = new LinkedHashSet<>(vectorResults.stream().map(SearchResultDto::content).toList());
        int addedFromKeywordSearch = 0;
        for (SearchResultDto candidate : keywordResults) {
            if (seenContent.add(candidate.content())) {
                merged.add(candidate);
                addedFromKeywordSearch++;
            }
        }

        log.info(
                "Recherche multi-store : '{}' -> {} résultats retenus (report topK={}, regulation quota={}, "
                        + "+{} par mots-clés)",
                query, merged.size(), topK, REGULATION_SUPPLEMENT_QUOTA, addedFromKeywordSearch
        );

        return merged;
    }
}
