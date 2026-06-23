package com.talan.finrag.service;

import org.springframework.web.multipart.MultipartFile;

public interface IParsingService {

    String extractText(MultipartFile file) throws Exception;
}
