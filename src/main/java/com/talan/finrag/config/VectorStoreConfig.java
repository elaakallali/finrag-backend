package com.talan.finrag.config;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

@Configuration
public class VectorStoreConfig {

    @Bean
    @Qualifier("reportVectorStore")
    public VectorStore reportVectorStore(
            JdbcTemplate jdbcTemplate,
            EmbeddingModel embeddingModel,
            VectorStoreProperties properties
    ) {
        return buildPgVectorStore(jdbcTemplate, embeddingModel, properties, properties.reportTable());
    }

    @Bean
    @Qualifier("regulationVectorStore")
    public VectorStore regulationVectorStore(
            JdbcTemplate jdbcTemplate,
            EmbeddingModel embeddingModel,
            VectorStoreProperties properties
    ) {
        return buildPgVectorStore(jdbcTemplate, embeddingModel, properties, properties.regulationTable());
    }

    @Bean
    @Qualifier("benchmarkVectorStore")
    public VectorStore benchmarkVectorStore(
            JdbcTemplate jdbcTemplate,
            EmbeddingModel embeddingModel,
            VectorStoreProperties properties,
            BenchmarkProperties benchmarkProperties
    ) {
        return buildPgVectorStore(jdbcTemplate, embeddingModel, properties, benchmarkProperties.vectorStoreTable());
    }

    private VectorStore buildPgVectorStore(
            JdbcTemplate jdbcTemplate,
            EmbeddingModel embeddingModel,
            VectorStoreProperties properties,
            String tableName
    ) {
        return PgVectorStore.builder(jdbcTemplate, embeddingModel)
                .dimensions(properties.dimension())
                .schemaName(properties.schema())
                .vectorTableName(tableName)
                .distanceType(PgVectorStore.PgDistanceType.COSINE_DISTANCE)
                .indexType(PgVectorStore.PgIndexType.HNSW)
                .initializeSchema(true)
                .build();
    }
}
