package com.talan.finrag.service;

import com.talan.finrag.dto.SearchResultDto;

import java.util.List;

public interface IPromptBuilder {

    String build(String question, List<SearchResultDto> chunks);
}
