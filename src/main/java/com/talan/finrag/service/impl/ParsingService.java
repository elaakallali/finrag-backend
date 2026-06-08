package com.talan.finrag.service.impl;

import org.apache.tika.metadata.Metadata;
import org.apache.tika.parser.AutoDetectParser;
import org.apache.tika.parser.ParseContext;
import org.apache.tika.sax.BodyContentHandler;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ParsingService {

    public String extractText(MultipartFile file) throws Exception {

        AutoDetectParser parser = new AutoDetectParser();

        BodyContentHandler handler = new BodyContentHandler(-1);

        Metadata metadata = new Metadata();

        parser.parse(
                file.getInputStream(),
                handler,
                metadata,
                new ParseContext()
        );

        return handler.toString();
    }
}