package com.talan.finrag.util;

import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class PageMetadataResolver {

    private static final Pattern PAGE_SECTION_HEADING_PATTERN =
            Pattern.compile("(?i)^page\\s+(\\d+)\\s*-\\s*(.+?)\\s*$");
    private static final Pattern PAGE_ONLY_HEADING_PATTERN =
            Pattern.compile("(?i)^page\\s+(\\d+)\\s*$");
    private static final Pattern PAGE_PATTERN = Pattern.compile("(?i)\\bpage\\s+(\\d+)\\b");

    private final ChunkIdGenerator chunkIdGenerator;

    public PageMetadataResolver(ChunkIdGenerator chunkIdGenerator) {
        this.chunkIdGenerator = chunkIdGenerator;
    }

    public HeadingInfo parseHeading(String rawHeading, Integer currentPage) {
        Matcher pageSectionMatcher = PAGE_SECTION_HEADING_PATTERN.matcher(rawHeading);
        if (pageSectionMatcher.matches()) {
            Integer page = Integer.parseInt(pageSectionMatcher.group(1));
            String title = pageSectionMatcher.group(2).trim();
            return new HeadingInfo(title.isEmpty() ? rawHeading : title, page);
        }

        Matcher pageOnlyMatcher = PAGE_ONLY_HEADING_PATTERN.matcher(rawHeading);
        if (pageOnlyMatcher.matches()) {
            Integer page = Integer.parseInt(pageOnlyMatcher.group(1));
            return new HeadingInfo(rawHeading, page);
        }

        Integer headingPage = extractPageNumber(rawHeading);
        return new HeadingInfo(rawHeading, headingPage != null ? headingPage : currentPage);
    }

    public Integer extractPageNumber(String title) {
        Matcher matcher = PAGE_PATTERN.matcher(title == null ? "" : title);
        if (matcher.find()) {
            return Integer.parseInt(matcher.group(1));
        }
        return null;
    }

    public PageRange consumePageRange(
            String title,
            Map<String, List<PageRange>> inferredPageRanges,
            Map<String, AtomicInteger> titleOccurrences
    ) {
        String key = chunkIdGenerator.normalizeSectionKey(title);
        List<PageRange> ranges = inferredPageRanges.get(key);
        if (ranges == null || ranges.isEmpty()) {
            return null;
        }

        int occurrence = titleOccurrences
                .computeIfAbsent(key, ignored -> new AtomicInteger(0))
                .getAndIncrement();

        if (occurrence >= ranges.size()) {
            return ranges.get(ranges.size() - 1);
        }

        return ranges.get(occurrence);
    }

    public Map<String, List<PageRange>> loadSectionPageRangesFromPages() {
        Map<String, List<PageRange>> pageRangesByTitle = new HashMap<>();

        try {
            Path projectRoot = Path.of(System.getProperty("user.dir"));
            Path blocksDir = projectRoot.resolve("blocks");
            Path pythonExe = projectRoot.resolve("parser-service").resolve("venv").resolve("Scripts").resolve("python.exe");

            if (!Files.isDirectory(blocksDir) || !Files.exists(pythonExe)) {
                return pageRangesByTitle;
            }

            for (PageHeading pageHeading : extractPageHeadings(blocksDir, pythonExe)) {
                pageRangesByTitle
                        .computeIfAbsent(chunkIdGenerator.normalizeSectionKey(pageHeading.title()), ignored -> new ArrayList<>())
                        .add(new PageRange(pageHeading.page(), pageHeading.page()));
            }
        } catch (Exception ignored) {
            return pageRangesByTitle;
        }

        return pageRangesByTitle;
    }

    private List<PageHeading> extractPageHeadings(Path blocksDir, Path pythonExe) {
        List<PageHeading> headings = new ArrayList<>();
        String script = String.join("\n",
                "import re",
                "import sys",
                "from pathlib import Path",
                "from tempfile import NamedTemporaryFile",
                "from pypdf import PdfReader, PdfWriter",
                "from docling.document_converter import DocumentConverter",
                "blocks_dir = Path(sys.argv[1])",
                "converter = DocumentConverter()",
                "block_files = sorted(blocks_dir.glob('*.pdf'), key=lambda p: int(re.search(r'block_(\\d+)_', p.name).group(1)))",
                "for block_file in block_files:",
                "    m = re.search(r'block_(\\d+)_(\\d+)\\.pdf', block_file.name)",
                "    if not m:",
                "        continue",
                "    block_start = int(m.group(1))",
                "    reader = PdfReader(str(block_file))",
                "    for idx, page in enumerate(reader.pages):",
                "        global_page = block_start + idx",
                "        writer = PdfWriter()",
                "        writer.add_page(page)",
                "        with NamedTemporaryFile(suffix='.pdf', delete=False) as tmp:",
                "            tmp_path = Path(tmp.name)",
                "        try:",
                "            with open(tmp_path, 'wb') as f:",
                "                writer.write(f)",
                "            md = converter.convert(str(tmp_path)).document.export_to_markdown()",
                "            for line in md.splitlines():",
                "                line = line.strip()",
                "                if line.startswith('## '):",
                "                    print(f'{global_page}\\t{line[3:].strip()}')",
                "        finally:",
                "            try:",
                "                tmp_path.unlink(missing_ok=True)",
                "            except Exception:",
                "                pass"
        );

        try {
            ProcessBuilder processBuilder = new ProcessBuilder(
                    pythonExe.toString(),
                    "-c",
                    script,
                    blocksDir.toAbsolutePath().toString()
            );
            processBuilder.redirectErrorStream(true);
            processBuilder.environment().put("PYTHONIOENCODING", "utf-8");

            Process process = processBuilder.start();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8)
            )) {
                String line;
                while ((line = reader.readLine()) != null) {
                    String trimmed = line.trim();
                    if (trimmed.isEmpty() || !trimmed.contains("\t")) {
                        continue;
                    }

                    String[] parts = trimmed.split("\t", 2);
                    if (parts.length != 2) {
                        continue;
                    }

                    try {
                        headings.add(new PageHeading(Integer.parseInt(parts[0].trim()), parts[1].trim()));
                    } catch (NumberFormatException ignored) {
                        // Ignore non-heading log lines.
                    }
                }
            }
            process.waitFor();
        } catch (Exception ignored) {
            return headings;
        }

        return headings;
    }

    public record HeadingInfo(String title, Integer page) {
    }

    private record PageHeading(int page, String title) {
    }
}
