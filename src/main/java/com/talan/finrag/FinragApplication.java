package com.talan.finrag;

import com.talan.finrag.config.BenchmarkProperties;
import com.talan.finrag.config.VectorStoreProperties;
import org.springframework.ai.vectorstore.pgvector.autoconfigure.PgVectorStoreAutoConfiguration;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication(exclude = PgVectorStoreAutoConfiguration.class)
@EnableConfigurationProperties({VectorStoreProperties.class, BenchmarkProperties.class})
public class FinragApplication {

	public static void main(String[] args) {
		SpringApplication.run(FinragApplication.class, args);
	}

}
