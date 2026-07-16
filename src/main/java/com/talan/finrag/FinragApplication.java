package com.talan.finrag;

import com.talan.finrag.config.StorageProperties;
import com.talan.finrag.config.VectorStoreProperties;
import org.springframework.ai.vectorstore.pgvector.autoconfigure.PgVectorStoreAutoConfiguration;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication(exclude = PgVectorStoreAutoConfiguration.class)
@EnableConfigurationProperties({VectorStoreProperties.class, StorageProperties.class})
public class FinragApplication {

	public static void main(String[] args) {
		SpringApplication.run(FinragApplication.class, args);
	}

}
