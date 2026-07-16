package com.talan.finrag.model;

import java.nio.file.Path;

public record StoredDocumentInfo(
        Path path,
        String contentType
) {
}
