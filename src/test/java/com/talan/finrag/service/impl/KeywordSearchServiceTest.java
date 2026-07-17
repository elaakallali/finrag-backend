package com.talan.finrag.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.talan.finrag.config.VectorStoreProperties;
import com.talan.finrag.dto.SearchResultDto;
import com.talan.finrag.enums.DocumentType;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class KeywordSearchServiceTest {

    private final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
    private final VectorStoreProperties properties = new VectorStoreProperties(768, "public", "fin_report", "fin_regulation");
    private final KeywordSearchService keywordSearchService =
            new KeywordSearchService(jdbcTemplate, properties, new ObjectMapper());

    @Test
    void search_extractsKeywordsAndCombinesThemWithOr() {
        // plainto_tsquery() sur la phrase entière ferait un ET logique entre tous les mots (aucun
        // chunk ne contient toute la question) ; on vérifie ici que les mots-clés significatifs
        // ("chiffre", "affaires" -- "quel", "est", "le", "d'" sont filtrés) sont combinés en OU.
        withRowMapperResult(List.of());

        keywordSearchService.search("Quel est le chiffre d'affaires ?", 5, DocumentType.REPORT);

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> paramsCaptor = ArgumentCaptor.forClass(Object[].class);
        verify(jdbcTemplate).query(sqlCaptor.capture(), any(RowMapper.class), paramsCaptor.capture());

        assertThat(sqlCaptor.getValue()).contains("public.fin_report").contains("||");
        assertThat(paramsCaptor.getValue()).contains("chiffre", "affaires");
        assertThat(paramsCaptor.getValue()).doesNotContain("quel", "est", "le");
    }

    @Test
    void search_mapsRowsToSearchResultDto() {
        SearchResultDto expected = new SearchResultDto(
                "## Ventilation du chiffre d'affaires", Map.of("filename", "f.pdf", "page", 19), 0.098, DocumentType.REPORT
        );

        withRowMapperResult(List.of(expected));

        List<SearchResultDto> results = keywordSearchService.search("chiffre d'affaires", 5, DocumentType.REPORT);

        assertThat(results).containsExactly(expected);
    }

    @Test
    void search_withRegulationType_queriesRegulationTable() {
        withRowMapperResult(List.of());

        keywordSearchService.search("question réglementaire", 5, DocumentType.REGULATION);

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).query(sqlCaptor.capture(), any(RowMapper.class), any(Object[].class));
        assertThat(sqlCaptor.getValue()).contains("public.fin_regulation");
    }

    @Test
    void search_withOnlyStopwords_returnsEmptyWithoutQueryingDatabase() {
        List<SearchResultDto> results = keywordSearchService.search("est-ce que ?", 5, DocumentType.REPORT);

        assertThat(results).isEmpty();
    }

    @SuppressWarnings("unchecked")
    private void withRowMapperResult(List<SearchResultDto> rows) {
        when(jdbcTemplate.query(org.mockito.ArgumentMatchers.anyString(), any(RowMapper.class), any(Object[].class)))
                .thenAnswer(invocation -> {
                    RowMapper<SearchResultDto> mapper = invocation.getArgument(1);
                    List<SearchResultDto> mapped = new ArrayList<>();
                    for (SearchResultDto row : rows) {
                        ResultSet rs = mock(ResultSet.class);
                        when(rs.getString("content")).thenReturn(row.content());
                        when(rs.getString("metadata_json")).thenReturn(
                                new ObjectMapper().writeValueAsString(row.metadata()));
                        when(rs.getDouble("rank")).thenReturn(row.score());
                        mapped.add(mapper.mapRow(rs, 0));
                    }
                    return mapped;
                });
    }
}
