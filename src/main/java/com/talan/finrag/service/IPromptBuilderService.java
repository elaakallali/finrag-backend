package com.talan.finrag.service;

import com.talan.finrag.dto.PromptBuildResponseDto;

public interface IPromptBuilderService {

    PromptBuildResponseDto buildPrompt(String query, int topK);
}
