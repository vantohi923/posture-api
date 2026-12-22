package com.vantohi.posture_api.controller;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.vantohi.posture_api.dto.DailyStatsResponse;
import com.vantohi.posture_api.service.StatsService;

// Ziua 6
@RestController
public class StatsController {

    private final StatsService statsService;

    public StatsController(StatsService statsService) {
        this.statsService = statsService;
    }

    // GET /api/stats/daily?date=2027-01-10   (fără ?date=... -> ziua de azi)
    // @RequestParam = valoarea vine din partea de după „?” a adresei
    @GetMapping("/api/stats/daily")
    public DailyStatsResponse daily(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        if (date == null) {
            date = LocalDate.now();
        }
        return statsService.getDailyStats(date);
    }
}
