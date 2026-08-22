package com.talan.finrag.controller;

import com.talan.finrag.dto.DashboardStatsDto;
import com.talan.finrag.service.impl.DashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final DashboardService dashboardService;

    @GetMapping("/stats")
    public DashboardStatsDto stats(@RequestParam(defaultValue = "30d") String period) {
        return dashboardService.getStats(period);
    }
}
