package com.talan.finrag.service;

import com.talan.finrag.dto.BenchmarkReport;
import com.talan.finrag.dto.BenchmarkRunRequest;
import org.springframework.web.multipart.MultipartFile;

public interface IBenchmarkService {

    BenchmarkReport run(MultipartFile file, MultipartFile questionsFile, BenchmarkRunRequest request) throws Exception;
}
