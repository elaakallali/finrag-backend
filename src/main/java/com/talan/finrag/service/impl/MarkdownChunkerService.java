package com.talan.finrag.service.impl;

import com.talan.finrag.model.Chunk;
import com.talan.finrag.service.IMarkdownChunkerService;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class MarkdownChunkerService implements IMarkdownChunkerService {

    private static final int MAX_TEXT_CHUNK_SIZE = 1200;
    private static final int MAX_TABLE_CHUNK_SIZE = 1500;
    private static final int OVERLAP = 120;
    // Cf. TableChunker : la légende réelle des colonnes (ex. "Brut | Amort. | Net") est souvent
    // une ligne de données markdown, pas l'en-tête strict ; on l'inclut dans l'en-tête répété via
    // une heuristique générique (ligne de tête sans aucun chiffre = légende, pas donnée).
    private static final int MAX_EXTRA_HEADER_ROWS = 8;

    private static final Pattern HEADER_PATTERN = Pattern.compile("^(#{1,6})\\s+(.+)$");

    @Override
    public String normalize(String markdown) {
        return markdown.replace("\r\n", "\n").replace('\r', '\n');
    }

    @Override
    public List<Chunk> extractChunks(String normalizedMarkdown) {
        List<Chunk> chunks = new ArrayList<>();

        for (Section section : splitByHeaders(normalizedMarkdown)) {
            for (String block : splitIntoBlocks(section.body())) {
                String trimmed = block.strip();
                if (trimmed.isEmpty()) {
                    continue;
                }
                if (isTableBlock(trimmed)) {
                    chunks.addAll(splitTableBlock(section.title(), trimmed));
                } else {
                    chunks.addAll(splitTextBlock(section.title(), trimmed));
                }
            }
        }

        return chunks;
    }

    @Override
    public List<String> splitByHeading(String markdown) {
        String normalized = normalize(markdown);
        List<String> sections = new ArrayList<>();

        for (Section section : splitByHeaders(normalized)) {
            StringBuilder sb = new StringBuilder();
            if (!section.title().isBlank()) {
                sb.append("## ").append(section.title()).append("\n\n");
            }
            String body = section.body().strip();
            if (!body.isEmpty()) {
                sb.append(body);
            }
            String formatted = sb.toString().strip();
            if (!formatted.isEmpty()) {
                sections.add(formatted);
            }
        }

        return sections;
    }

    private List<Section> splitByHeaders(String markdown) {
        List<Section> sections = new ArrayList<>();
        String[] lines = markdown.split("\n", -1);

        String currentTitle = "";
        StringBuilder currentBody = new StringBuilder();

        for (String line : lines) {
            Matcher matcher = HEADER_PATTERN.matcher(line);
            if (matcher.matches()) {
                if (!currentBody.isEmpty() || !currentTitle.isEmpty()) {
                    sections.add(new Section(currentTitle, currentBody.toString()));
                }
                currentTitle = matcher.group(2).strip();
                currentBody = new StringBuilder();
            } else {
                if (!currentBody.isEmpty()) {
                    currentBody.append('\n');
                }
                currentBody.append(line);
            }
        }

        if (!currentBody.isEmpty() || !currentTitle.isEmpty() || sections.isEmpty()) {
            sections.add(new Section(currentTitle, currentBody.toString()));
        }

        return sections;
    }

    private List<String> splitIntoBlocks(String content) {
        List<String> blocks = new ArrayList<>();
        String[] lines = content.split("\n", -1);

        StringBuilder current = new StringBuilder();
        boolean inTable = false;

        for (String line : lines) {
            boolean tableLine = isTableLine(line);

            if (tableLine) {
                if (!inTable && !current.isEmpty()) {
                    blocks.add(current.toString());
                    current = new StringBuilder();
                }
                inTable = true;
                if (!current.isEmpty()) {
                    current.append('\n');
                }
                current.append(line);
            } else if (inTable && line.isBlank()) {
                if (!current.isEmpty()) {
                    current.append('\n');
                }
                current.append(line);
            } else {
                if (inTable) {
                    blocks.add(current.toString());
                    current = new StringBuilder();
                    inTable = false;
                }
                if (!current.isEmpty()) {
                    current.append('\n');
                }
                current.append(line);
            }
        }

        if (!current.isEmpty()) {
            blocks.add(current.toString());
        }

        return blocks;
    }

    private boolean isTableLine(String line) {
        String trimmed = line.strip();
        return trimmed.startsWith("|") && trimmed.endsWith("|");
    }

    private boolean isTableBlock(String block) {
        for (String line : block.split("\n")) {
            if (!line.isBlank() && isTableLine(line)) {
                return true;
            }
        }
        return false;
    }

    private List<Chunk> splitTextBlock(String title, String text) {
        if (text.length() <= MAX_TEXT_CHUNK_SIZE) {
            return List.of(new Chunk(0, title, text));
        }

        String[] paragraphs = text.split("\n\n+");
        if (paragraphs.length > 1) {
            return mergeParagraphs(title, paragraphs);
        }

        return fixedSizeSplit(title, text, MAX_TEXT_CHUNK_SIZE);
    }

    private List<Chunk> splitTableBlock(String title, String table) {
        if (table.length() <= MAX_TABLE_CHUNK_SIZE) {
            return List.of(new Chunk(0, title, table));
        }

        List<String> lines = new ArrayList<>();
        for (String line : table.split("\n")) {
            if (!line.isBlank()) {
                lines.add(line);
            }
        }
        if (lines.isEmpty()) {
            return List.of();
        }

        int headerEnd = 1;
        if (lines.size() > 1 && isTableSeparator(lines.get(1))) {
            headerEnd = 2;
        }

        int labelRowLimit = Math.min(headerEnd + MAX_EXTRA_HEADER_ROWS, lines.size());
        while (headerEnd < labelRowLimit && !containsDigit(lines.get(headerEnd))) {
            headerEnd++;
        }

        List<String> header = List.copyOf(lines.subList(0, Math.min(headerEnd, lines.size())));
        List<String> dataRows = headerEnd < lines.size()
                ? lines.subList(headerEnd, lines.size())
                : List.of();

        String headerText = String.join("\n", header);
        if (dataRows.isEmpty()) {
            return List.of(new Chunk(0, title, headerText));
        }

        List<Chunk> chunks = new ArrayList<>();
        StringBuilder current = new StringBuilder(headerText);

        for (String row : dataRows) {
            int projectedLength = current.length() + 1 + row.length();
            if (projectedLength > MAX_TABLE_CHUNK_SIZE && current.length() > headerText.length()) {
                chunks.add(new Chunk(0, title, current.toString()));
                current = new StringBuilder(headerText).append('\n').append(row);
            } else {
                current.append('\n').append(row);
            }
        }

        if (current.length() > headerText.length()) {
            chunks.add(new Chunk(0, title, current.toString()));
        }

        return chunks;
    }

    private boolean containsDigit(String line) {
        return line.chars().anyMatch(Character::isDigit);
    }

    private boolean isTableSeparator(String line) {
        String trimmed = line.strip();
        return trimmed.startsWith("|") && trimmed.chars().allMatch(c ->
                c == '|' || c == '-' || c == ':' || Character.isWhitespace(c));
    }

    private List<Chunk> mergeParagraphs(String title, String[] paragraphs) {
        List<Chunk> chunks = new ArrayList<>();
        StringBuilder current = new StringBuilder();

        for (String paragraph : paragraphs) {
            String trimmed = paragraph.strip();
            if (trimmed.isEmpty()) {
                continue;
            }

            if (trimmed.length() > MAX_TEXT_CHUNK_SIZE) {
                if (!current.isEmpty()) {
                    chunks.add(new Chunk(0, title, current.toString().strip()));
                    current = new StringBuilder();
                }
                chunks.addAll(fixedSizeSplit(title, trimmed, MAX_TEXT_CHUNK_SIZE));
                continue;
            }

            int projectedLength = current.isEmpty()
                    ? trimmed.length()
                    : current.length() + 2 + trimmed.length();

            if (projectedLength > MAX_TEXT_CHUNK_SIZE) {
                chunks.add(new Chunk(0, title, current.toString().strip()));
                current = new StringBuilder(trimmed);
            } else {
                if (!current.isEmpty()) {
                    current.append("\n\n");
                }
                current.append(trimmed);
            }
        }

        if (!current.isEmpty()) {
            chunks.add(new Chunk(0, title, current.toString().strip()));
        }

        return chunks;
    }

    private List<Chunk> fixedSizeSplit(String title, String text, int maxSize) {
        List<Chunk> chunks = new ArrayList<>();
        int start = 0;

        while (start < text.length()) {
            int end = Math.min(start + maxSize, text.length());

            if (end < text.length()) {
                int lastSpace = text.lastIndexOf(' ', end);
                if (lastSpace > start) {
                    end = lastSpace;
                }
            }

            String content = text.substring(start, end).strip();
            if (!content.isEmpty()) {
                chunks.add(new Chunk(0, title, content));
            }

            if (end >= text.length()) {
                break;
            }

            int nextStart = end - OVERLAP;
            if (nextStart <= start) {
                nextStart = end;
            }
            start = nextStart;
        }

        return chunks;
    }

    private record Section(String title, String body) {}
}
