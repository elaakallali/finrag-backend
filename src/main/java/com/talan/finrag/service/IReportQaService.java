package com.talan.finrag.service;

import com.talan.finrag.dto.ReportAnswerResponseDto;
import com.talan.finrag.dto.SearchAnswerStreamEventDto;
import com.talan.finrag.dto.SearchHistoryItemDto;
import reactor.core.publisher.Flux;

import java.util.List;

public interface IReportQaService {

    ReportAnswerResponseDto askReport(String query, int topK);

    ReportAnswerResponseDto askReport(String query, int topK, List<SearchHistoryItemDto> conversationHistory);

    ReportAnswerResponseDto askReport(
            String query,
            int topK,
            List<SearchHistoryItemDto> conversationHistory,
            String reportIngestionKey
    );

    Flux<SearchAnswerStreamEventDto> streamAskReport(String query, int topK);

    Flux<SearchAnswerStreamEventDto> streamAskReport(String query, int topK, List<SearchHistoryItemDto> conversationHistory);

    Flux<SearchAnswerStreamEventDto> streamAskReport(
            String query,
            int topK,
            List<SearchHistoryItemDto> conversationHistory,
            String reportIngestionKey
    );
}
