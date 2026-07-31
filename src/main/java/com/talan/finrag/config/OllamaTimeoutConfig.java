package com.talan.finrag.config;

import org.springframework.ai.model.ollama.autoconfigure.OllamaConnectionDetails;
import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.DefaultResponseErrorHandler;
import org.springframework.web.client.ResponseErrorHandler;
import org.springframework.web.client.RestClient;

import java.time.Duration;

@Configuration
public class OllamaTimeoutConfig {

    private static final Duration OLLAMA_CONNECT_TIMEOUT = Duration.ofSeconds(30);
    private static final Duration OLLAMA_READ_TIMEOUT = Duration.ofMinutes(6);

    @Bean
    @Primary
    public OllamaApi ollamaApi(
            OllamaConnectionDetails connectionDetails,
            ResponseErrorHandler responseErrorHandler
    ) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(OLLAMA_CONNECT_TIMEOUT);
        requestFactory.setReadTimeout(OLLAMA_READ_TIMEOUT);

        RestClient.Builder restClientBuilder = RestClient.builder()
                .requestFactory(requestFactory);

        return OllamaApi.builder()
                .baseUrl(connectionDetails.getBaseUrl())
                .restClientBuilder(restClientBuilder)
                .responseErrorHandler(responseErrorHandler == null
                        ? new DefaultResponseErrorHandler()
                        : responseErrorHandler)
                .build();
    }
}
