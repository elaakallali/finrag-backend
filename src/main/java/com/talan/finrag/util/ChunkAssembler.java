package com.talan.finrag.util;

import com.talan.finrag.model.Chunk;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class ChunkAssembler {

    public List<Chunk> fromSections(List<String> sections) {
        List<Chunk> result = new ArrayList<>();

        for (int i = 0; i < sections.size(); i++) {
            String section = sections.get(i);
            String title = section
                    .split("\n")[0]
                    .replace("##", "")
                    .trim();

            result.add(new Chunk(i, title, section));
        }

        return result;
    }
}
