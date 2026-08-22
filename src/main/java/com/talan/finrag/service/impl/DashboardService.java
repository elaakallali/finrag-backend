package com.talan.finrag.service.impl;

import com.talan.finrag.config.VectorStoreProperties;
import com.talan.finrag.dto.DashboardStatsDto;
import com.talan.finrag.dto.DashboardStatsDto.ActivityItemDto;
import com.talan.finrag.dto.DashboardStatsDto.LastIngestionDto;
import com.talan.finrag.dto.DashboardStatsDto.MonthlyUploadDto;
import com.talan.finrag.entity.DocumentIngestion;
import com.talan.finrag.enums.DocumentType;
import com.talan.finrag.enums.IngestionStatus;
import com.talan.finrag.repository.DocumentIngestionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

@Slf4j
@Service
@RequiredArgsConstructor
public class DashboardService {

    private static final ZoneId ZONE = ZoneId.of("Europe/Paris");
    private static final DateTimeFormatter UPDATED_FMT =
            DateTimeFormatter.ofPattern("d MMMM yyyy — hh:mm a", Locale.ENGLISH);

    private final DocumentIngestionRepository documentIngestionRepository;
    private final JdbcTemplate jdbcTemplate;
    private final VectorStoreProperties vectorStoreProperties;

    @Transactional(readOnly = true)
    public DashboardStatsDto getStats(String period) {
        String normalizedPeriod = normalizePeriod(period);
        Instant now = Instant.now();
        Instant periodStart = periodStart(normalizedPeriod, now);
        long periodDays = periodDays(normalizedPeriod);
        Instant previousStart = periodStart.minusSeconds(periodDays * 24L * 3600L);

        List<DocumentIngestion> all = documentIngestionRepository.findAllByOrderByUploadedAtDesc();

        List<DocumentIngestion> inPeriod = all.stream()
                .filter(d -> !d.getUploadedAt().isBefore(periodStart))
                .toList();
        List<DocumentIngestion> previousPeriod = all.stream()
                .filter(d -> !d.getUploadedAt().isBefore(previousStart) && d.getUploadedAt().isBefore(periodStart))
                .toList();

        // Totaux globaux (cartes) ; la période sert uniquement aux tendances
        long reports = countByType(all, DocumentType.REPORT);
        long regulations = countByType(all, DocumentType.REGULATION);
        long total = reports + regulations;
        long chunks = sumChunks(all);

        long periodReports = countByType(inPeriod, DocumentType.REPORT);
        long periodRegulations = countByType(inPeriod, DocumentType.REGULATION);
        long periodTotal = periodReports + periodRegulations;
        long periodChunks = sumChunks(inPeriod);

        long prevReports = countByType(previousPeriod, DocumentType.REPORT);
        long prevRegulations = countByType(previousPeriod, DocumentType.REGULATION);
        long prevTotal = prevReports + prevRegulations;
        long prevChunks = sumChunks(previousPeriod);

        long embeddings = countEmbeddings();
        long indexedChunks = sumChunks(all.stream()
                .filter(d -> d.getStatus() == IngestionStatus.INDEXED)
                .toList());
        boolean synced = embeddings > 0 && embeddings >= indexedChunks;

        LastIngestionDto lastIngestion = all.stream()
                .findFirst()
                .map(d -> new LastIngestionDto(
                        d.getFilename(),
                        d.getUploadedAt().toString(),
                        d.getStatus().name().toLowerCase()
                ))
                .orElse(null);

        return new DashboardStatsDto(
                UPDATED_FMT.format(now.atZone(ZONE)),
                normalizedPeriod,
                total,
                reports,
                regulations,
                chunks,
                embeddings,
                trendPct(periodTotal, prevTotal),
                trendPct(periodReports, prevReports),
                trendPct(periodRegulations, prevRegulations),
                trendPct(periodChunks, prevChunks),
                synced,
                lastIngestion,
                buildMonthlyUploads(all),
                buildRecentActivity(all)
        );
    }

    private List<MonthlyUploadDto> buildMonthlyUploads(List<DocumentIngestion> all) {
        YearMonth current = YearMonth.now(ZONE);
        List<MonthlyUploadDto> months = new ArrayList<>(6);
        for (int i = 5; i >= 0; i--) {
            YearMonth ym = current.minusMonths(i);
            Instant start = ym.atDay(1).atStartOfDay(ZONE).toInstant();
            Instant end = ym.plusMonths(1).atDay(1).atStartOfDay(ZONE).toInstant();
            long reports = all.stream()
                    .filter(d -> d.getDocumentType() == DocumentType.REPORT)
                    .filter(d -> inRange(d.getUploadedAt(), start, end))
                    .count();
            long regulations = all.stream()
                    .filter(d -> d.getDocumentType() == DocumentType.REGULATION)
                    .filter(d -> inRange(d.getUploadedAt(), start, end))
                    .count();
            String label = ym.getMonth().getDisplayName(TextStyle.SHORT, Locale.ENGLISH);
            months.add(new MonthlyUploadDto(label, ym.getYear(), reports, regulations));
        }
        return months;
    }

    private List<ActivityItemDto> buildRecentActivity(List<DocumentIngestion> all) {
        return all.stream()
                .sorted(Comparator.comparing(DocumentIngestion::getUploadedAt).reversed())
                .limit(8)
                .map(d -> {
                    String statusLabel = activityStatus(d);
                    return new ActivityItemDto(
                            d.getId().toString(),
                            shortName(d.getFilename()),
                            statusLabel,
                            d.getCurrentStep(),
                            d.getUploadedAt().toString(),
                            toneFor(d)
                    );
                })
                .toList();
    }

    private String activityStatus(DocumentIngestion d) {
        return switch (d.getStatus()) {
            case INDEXED -> "completed";
            case FAILED -> "failed";
            case PROCESSING -> d.getCurrentStep() != null && !d.getCurrentStep().isBlank()
                    ? d.getCurrentStep().toLowerCase(Locale.ROOT)
                    : "processing";
        };
    }

    private String toneFor(DocumentIngestion d) {
        return switch (d.getStatus()) {
            case INDEXED -> "success";
            case FAILED -> "danger";
            case PROCESSING -> "primary";
        };
    }

    private String shortName(String filename) {
        if (filename == null || filename.isBlank()) {
            return "document";
        }
        String base = filename;
        int dot = filename.lastIndexOf('.');
        if (dot > 0) {
            base = filename.substring(0, dot);
        }
        return base.length() > 28 ? base.substring(0, 28) + "…" : base;
    }

    private long countEmbeddings() {
        try {
            String schema = vectorStoreProperties.schema();
            String report = qualified(schema, vectorStoreProperties.reportTable());
            String regulation = qualified(schema, vectorStoreProperties.regulationTable());
            Long reports = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + report, Long.class);
            Long regulations = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + regulation, Long.class);
            return Objects.requireNonNullElse(reports, 0L) + Objects.requireNonNullElse(regulations, 0L);
        } catch (Exception e) {
            log.warn("Impossible de compter les embeddings: {}", e.getMessage());
            return 0L;
        }
    }

    private static String qualified(String schema, String table) {
        if (schema == null || schema.isBlank()) {
            return table;
        }
        return schema + "." + table;
    }

    private static long countByType(List<DocumentIngestion> docs, DocumentType type) {
        return docs.stream().filter(d -> d.getDocumentType() == type).count();
    }

    private static long sumChunks(List<DocumentIngestion> docs) {
        return docs.stream()
                .map(DocumentIngestion::getChunkCount)
                .filter(Objects::nonNull)
                .mapToLong(Integer::longValue)
                .sum();
    }

    private static boolean inRange(Instant value, Instant start, Instant end) {
        return !value.isBefore(start) && value.isBefore(end);
    }

    private static Double trendPct(long current, long previous) {
        if (previous <= 0) {
            return current > 0 ? 100.0 : null;
        }
        return Math.round(((current - previous) * 1000.0) / previous) / 10.0;
    }

    private static String normalizePeriod(String period) {
        if (period == null) {
            return "30d";
        }
        return switch (period.trim().toLowerCase(Locale.ROOT)) {
            case "7d", "7", "week" -> "7d";
            case "90d", "90", "quarter" -> "90d";
            default -> "30d";
        };
    }

    private static Instant periodStart(String period, Instant now) {
        LocalDate today = LocalDate.ofInstant(now, ZONE);
        return switch (period) {
            case "7d" -> today.minusDays(7).atStartOfDay(ZONE).toInstant();
            case "90d" -> today.minusDays(90).atStartOfDay(ZONE).toInstant();
            default -> today.minusDays(30).atStartOfDay(ZONE).toInstant();
        };
    }

    private static long periodDays(String period) {
        return switch (period) {
            case "7d" -> 7L;
            case "90d" -> 90L;
            default -> 30L;
        };
    }
}
