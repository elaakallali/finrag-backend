package com.talan.finrag.service;

import com.talan.finrag.dto.ReportAnswerResponseDto;

public interface IReportQaService {

    ReportAnswerResponseDto askReport(String query, int topK);
}
