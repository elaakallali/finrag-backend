package com.talan.finrag.controller;

import com.talan.finrag.dto.DocumentChunkDto;
import com.talan.finrag.model.Chunk;
import com.talan.finrag.service.IChunkingService;
import com.talan.finrag.service.IDynamicChunkingService;
import com.talan.finrag.service.IParsingService;
import com.talan.finrag.service.impl.ChunkingStrategyFactory;
import com.talan.finrag.service.impl.ParsingService;
import org.springframework.http.MediaType;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/documents")
@RequiredArgsConstructor
public class DocumentController {

    private final ParsingService parsingService;
    private final ChunkingStrategyFactory chunkingStrategyFactory;
    private final IParsingService parsingServiceV2;
    private final IDynamicChunkingService dynamicChunkingService;

    @PostMapping("/upload")
    public List<Chunk> uploadDocument(

            @RequestParam("file")
            MultipartFile file,

            @RequestParam(defaultValue = "HEADING")
            String strategy

    ) throws Exception {

        String markdown =
                parsingService.extractText(file);

        IChunkingService chunkingService =
                chunkingStrategyFactory.getStrategy(strategy);

        List<String> sections =
                chunkingService.chunkDocument(markdown);

        return buildChunks(sections);
    }

    @PostMapping("/upload/chunks")
    public List<Chunk> uploadDocumentChunks(

            @RequestParam("file")
            MultipartFile file,

            @RequestParam(defaultValue = "HEADING")
            String strategy

    ) throws Exception {

        String markdown =
                parsingService.extractText(file);

        IChunkingService chunkingService =
                chunkingStrategyFactory.getStrategy(strategy);

        List<String> sections =
                chunkingService.chunkDocument(markdown);

        return buildChunks(sections);
    }

    @PostMapping(
            value = "/upload/raw",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = "text/plain;charset=UTF-8"
    )
    public String uploadDocumentRaw(
            @RequestParam("file") MultipartFile file
    ) throws Exception {
        return parsingServiceV2.extractText(file);
    }

    @PostMapping(
            value = "/upload/dynamic-chunks",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE + ";charset=UTF-8"
    )
    public List<DocumentChunkDto> uploadDocumentDynamicChunks(
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "markdown") String chunkingStrategy
    ) throws Exception {
        String markdown = parsingServiceV2.extractText(file);
        return dynamicChunkingService.chunk(markdown, file.getOriginalFilename(), chunkingStrategy);
    }

    private List<Chunk> buildChunks(List<String> sections) {

        List<Chunk> result =
                new ArrayList<>();

        for (int i = 0; i < sections.size(); i++) {

            String section = sections.get(i);

            String title = section
                    .split("\n")[0]
                    .replace("##", "")
                    .trim();

            result.add(
                    new Chunk(
                            i,
                            title,
                            section
                    )
            );
        }

        return result;
    }
}
