package com.talan.finrag.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "finrag.vectorstore")
public record VectorStoreProperties(
        int dimension,
        String schema,
        String reportTable,
        String regulationTable
) {}
