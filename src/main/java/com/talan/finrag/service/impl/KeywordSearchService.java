package com.talan.finrag.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.talan.finrag.config.VectorStoreProperties;
import com.talan.finrag.dto.SearchResultDto;
import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.service.IKeywordSearchService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Slf4j
@Service
@RequiredArgsConstructor
public class KeywordSearchService implements IKeywordSearchService {

    // plainto_tsquery() sur la question entière fait un ET logique entre tous ses mots : une
    // phrase complète ("Quel est le montant net du chiffre d'affaires 2025 ?") ne matche alors
    // presque jamais un chunk (aucun ne contient mot pour mot toute la question). On extrait donc
    // les mots significatifs de la question et on les combine en OU (au moins un mot-clé présent),
    // ts_rank favorisant naturellement les chunks qui en matchent le plus.
    private static final Set<String> STOPWORDS = Set.of(
            "le", "la", "les", "un", "une", "des", "de", "du", "et", "est", "sont", "quel", "quelle",
            "quels", "quelles", "pour", "dans", "sur", "par", "au", "aux", "ce", "ces", "cet", "cette",
            "son", "sa", "ses", "que", "qui", "quoi", "a", "en", "il", "elle", "vous", "nous", "avec",
            "combien", "comment", "quand"
    );

    private static final String SEARCH_SQL = """
            SELECT content, metadata::text AS metadata_json,
                   ts_rank(to_tsvector('french', content), (%s)) AS rank
            FROM %s.%s
            WHERE to_tsvector('french', content) @@ (%s)
            ORDER BY rank DESC
            LIMIT ?
            """;

    private final JdbcTemplate jdbcTemplate;
    private final VectorStoreProperties vectorStoreProperties;
    private final ObjectMapper objectMapper;

    @Override
    public List<SearchResultDto> search(String query, int limit, DocumentType documentType) {
        List<String> keywords = extractKeywords(query);
        if (keywords.isEmpty()) {
            return List.of();
        }

        String table = documentType == DocumentType.REGULATION
                ? vectorStoreProperties.regulationTable()
                : vectorStoreProperties.reportTable();

        String orTsquery = keywords.stream()
                .map(keyword -> "plainto_tsquery('french', ?)")
                .collect(Collectors.joining(" || "));
        String sql = SEARCH_SQL.formatted(orTsquery, vectorStoreProperties.schema(), table, orTsquery);

        List<Object> params = new ArrayList<>();
        params.addAll(keywords);
        params.addAll(keywords);
        params.add(limit);

        List<SearchResultDto> results = jdbcTemplate.query(
                sql,
                (rs, rowNum) -> new SearchResultDto(
                        rs.getString("content"),
                        parseMetadata(rs.getString("metadata_json")),
                        rs.getDouble("rank"),
                        documentType
                ),
                params.toArray()
        );

        log.info("Recherche par mots-clés dans {} : {} -> {} résultats", documentType.getValue(), keywords, results.size());
        return results;
    }

    private List<String> extractKeywords(String query) {
        if (query == null || query.isBlank()) {
            return List.of();
        }
        return Stream.of(query.toLowerCase().split("[^\\p{L}0-9]+"))
                .filter(word -> word.length() > 2 && !STOPWORDS.contains(word))
                .distinct()
                .toList();
    }

    private Map<String, Object> parseMetadata(String metadataJson) {
        if (metadataJson == null || metadataJson.isBlank()) {
            return Collections.emptyMap();
        }
        try {
            return objectMapper.readValue(metadataJson, Map.class);
        } catch (JsonProcessingException e) {
            log.warn("Métadonnées illisibles pour un résultat de recherche par mots-clés : {}", e.getMessage());
            return Collections.emptyMap();
        }
    }
}
