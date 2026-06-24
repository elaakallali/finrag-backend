package com.talan.finrag.util;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class TextChunker {

    public List<String> splitTextContent(String text, int maxChars, int overlap) {
        List<String> parts = new ArrayList<>();
        String[] paragraphs = text.split("(?:\\R\\s*\\R)+");
        StringBuilder current = new StringBuilder();

        for (String paragraph : paragraphs) {
            String cleaned = paragraph.trim();
            if (cleaned.isEmpty()) {
                continue;
            }

            if (current.length() == 0) {
                current.append(cleaned);
                continue;
            }

            if (current.length() + 2 + cleaned.length() <= maxChars) {
                current.append(System.lineSeparator()).append(System.lineSeparator()).append(cleaned);
                continue;
            }

            parts.add(current.toString().trim());
            current = new StringBuilder(buildOverlapTail(current.toString(), overlap));
            if (current.length() > 0) {
                current.append(System.lineSeparator()).append(System.lineSeparator());
            }
            current.append(cleaned);
        }

        if (current.length() > 0) {
            parts.add(current.toString().trim());
        }

        return parts;
    }

    private String buildOverlapTail(String content, int overlap) {
        String trimmed = content == null ? "" : content.trim();
        if (trimmed.length() <= overlap) {
            return trimmed;
        }
        return trimmed.substring(trimmed.length() - overlap);
    }
}
