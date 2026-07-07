package com.talan.finrag.dto;

import java.util.List;

/**
 * 2 paramètres variables par combinaison : méthode (strategies) et taille (chunkSizesTokens).
 * overlapRatio est déjà un paramètre à part entière (porté par ChunkingConfig) mais reste
 * une valeur unique appliquée à toutes les combinaisons pour l'instant ; il suffira de le
 * transformer en List<Double> pour le faire varier lui aussi plus tard, sans toucher au reste.
 */
public record BenchmarkRunRequest(
        List<String> strategies,
        List<Integer> chunkSizesTokens,
        Double overlapRatio,
        Integer topK
) {}
