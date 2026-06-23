package com.talan.finrag.controller;

import com.talan.finrag.model.Chunk;
import com.talan.finrag.service.IChunkingService;
import com.talan.finrag.service.impl.ChunkingStrategyFactory;
import com.talan.finrag.service.impl.ParsingService;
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