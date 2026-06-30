package com.talan.finrag.service;

import com.talan.finrag.dto.FinancialTestCase;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

public interface IQuestionSetLoader {

    List<FinancialTestCase> load(InputStream questionsJson) throws IOException;
}
