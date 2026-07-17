package com.talan.finrag.service;

import com.talan.finrag.dto.QueryResponseDto;

public interface IReportQueryService {

    QueryResponseDto ask(String question, Integer topK);
}
