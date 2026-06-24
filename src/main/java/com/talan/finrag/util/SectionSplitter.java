package com.talan.finrag.util;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class SectionSplitter {

    private static final Pattern HEADING_PATTERN = Pattern.compile("^##\\s+(.+?)\\s*$");

    private final PageMetadataResolver pageMetadataResolver;

    public SectionSplitter(PageMetadataResolver pageMetadataResolver) {
        this.pageMetadataResolver = pageMetadataResolver;
    }

    public List<SectionBlock> splitIntoSections(String markdown, Map<String, List<PageRange>> inferredPageRanges) {
        List<SectionBlock> sections = new ArrayList<>();
        String[] lines = markdown.split("\\R", -1);

        String currentTitle = "Document Introduction";
        StringBuilder currentContent = new StringBuilder();
        Integer currentPage = null;
        Map<String, AtomicInteger> titleOccurrences = new HashMap<>();

        for (String line : lines) {
            String trimmed = line.trim();
            Matcher matcher = HEADING_PATTERN.matcher(trimmed);

            if (matcher.matches()) {
                addSectionIfNotEmpty(
                        sections,
                        currentTitle,
                        currentContent.toString(),
                        currentPage,
                        inferredPageRanges,
                        titleOccurrences
                );
                PageMetadataResolver.HeadingInfo headingInfo =
                        pageMetadataResolver.parseHeading(matcher.group(1).trim(), currentPage);
                currentTitle = headingInfo.title();
                currentPage = headingInfo.page();
                currentContent.setLength(0);
            } else {
                currentContent.append(line).append(System.lineSeparator());
            }
        }

        addSectionIfNotEmpty(
                sections,
                currentTitle,
                currentContent.toString(),
                currentPage,
                inferredPageRanges,
                titleOccurrences
        );
        return sections;
    }

    private void addSectionIfNotEmpty(
            List<SectionBlock> sections,
            String title,
            String content,
            Integer inheritedPage,
            Map<String, List<PageRange>> inferredPageRanges,
            Map<String, AtomicInteger> titleOccurrences
    ) {
        String normalized = content == null ? "" : content.trim();
        if (normalized.isEmpty()) {
            return;
        }

        Integer headingPage = pageMetadataResolver.extractPageNumber(title);
        PageRange inferredRange = pageMetadataResolver.consumePageRange(title, inferredPageRanges, titleOccurrences);
        Integer effectivePageStart = headingPage != null ? headingPage : inheritedPage;
        Integer effectivePageEnd = headingPage != null ? headingPage : inheritedPage;

        if (inferredRange != null) {
            effectivePageStart = inferredRange.start();
            effectivePageEnd = inferredRange.end();
        }

        sections.add(new SectionBlock(title, normalized, effectivePageStart, effectivePageEnd));
    }
}
