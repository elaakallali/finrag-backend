package com.talan.finrag.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "finrag.storage")
public record StorageProperties(
        String uploadDir
) {
}
