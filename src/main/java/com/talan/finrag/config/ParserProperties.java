package com.talan.finrag.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "finrag.parser")
public record ParserProperties(
        String baseDir,
        String python,
        Scripts scripts,
        String outputDir
) {

    public record Scripts(String split, String parse) {}
}
