package com.talan.finrag.service;

import com.talan.finrag.dto.FinancialTestCase;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

public interface IQuestionSetLoader {

    List<FinancialTestCase> load(MultipartFile questionsFile) throws IOException;
}
