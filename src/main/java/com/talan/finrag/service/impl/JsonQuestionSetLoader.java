package com.talan.finrag.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.talan.finrag.dto.FinancialTestCase;
import com.talan.finrag.dto.FinancialTestSuite;
import com.talan.finrag.service.IQuestionSetLoader;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

@Service
@RequiredArgsConstructor
public class JsonQuestionSetLoader implements IQuestionSetLoader {

    private final ObjectMapper objectMapper;

    @Override
    public List<FinancialTestCase> load(InputStream questionsJson) throws IOException {
        return objectMapper.readValue(questionsJson, FinancialTestSuite.class).cases();
    }
}
