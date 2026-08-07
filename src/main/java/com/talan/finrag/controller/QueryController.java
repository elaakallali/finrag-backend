package com.talan.finrag.controller;

import com.talan.finrag.dto.QueryRequestDto;
import com.talan.finrag.service.IReportQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class QueryController {

    private final IReportQueryService reportQueryService;

    @PostMapping(value = "/report/query", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> queryReport(@RequestBody QueryRequestDto request) {
        if (request.conversationId() == null) {
            return Flux.error(new IllegalArgumentException("conversationId requis"));
        }
        return reportQueryService.ask(request.question(), request.topK(), request.conversationId());
    }
}
