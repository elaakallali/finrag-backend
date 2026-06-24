package com.talan.finrag.util;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class TableChunker {

    public List<String> splitMarkdownTable(List<String> tableLines, int maxTableRows) {
        List<String> chunks = new ArrayList<>();
        if (tableLines.isEmpty()) {
            return chunks;
        }

        if (tableLines.size() <= 2) {
            chunks.add(String.join(System.lineSeparator(), tableLines));
            return chunks;
        }

        String header = tableLines.get(0);
        String separator = tableLines.get(1);
        List<String> dataRows = tableLines.subList(2, tableLines.size());

        if (dataRows.size() <= maxTableRows) {
            chunks.add(String.join(System.lineSeparator(), tableLines));
            return chunks;
        }

        for (int start = 0; start < dataRows.size(); start += maxTableRows) {
            int end = Math.min(start + maxTableRows, dataRows.size());
            List<String> chunkLines = new ArrayList<>();
            chunkLines.add(header);
            chunkLines.add(separator);
            chunkLines.addAll(dataRows.subList(start, end));
            chunks.add(String.join(System.lineSeparator(), chunkLines));
        }

        return chunks;
    }
}
