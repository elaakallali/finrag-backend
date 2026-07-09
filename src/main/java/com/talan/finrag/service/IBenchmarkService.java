package com.talan.finrag.service;

import com.talan.finrag.dto.BenchmarkRunResponseDto;
import org.springframework.web.multipart.MultipartFile;

public interface IBenchmarkService {

    BenchmarkRunResponseDto run(MultipartFile documentFile, MultipartFile questionsFile) throws Exception;
}
