package com.talan.finrag.service;

import com.talan.finrag.dto.RagQueryResponseDto;

public interface IRagQueryService {

    RagQueryResponseDto ask(String question);
}
