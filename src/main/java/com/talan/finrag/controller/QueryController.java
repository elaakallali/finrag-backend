package com.talan.finrag.controller;

import com.talan.finrag.dto.QueryRequestDto;
import com.talan.finrag.dto.QueryResponseDto;
import com.talan.finrag.service.IReportQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class QueryController {

    private final IReportQueryService reportQueryService;

    @PostMapping("/report/query")
    public ResponseEntity<QueryResponseDto> queryReport(@RequestBody QueryRequestDto request) {
        return ResponseEntity.ok(reportQueryService.ask(request.question(), request.topK()));
    }
}
