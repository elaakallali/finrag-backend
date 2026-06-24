package com.talan.finrag.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocumentChunkDto {

    private String chunkId;
    private String sourceName;
    private String sectionTitle;
    private String chunkType;
    private Integer pageStart;
    private Integer pageEnd;
    private String content;
}
