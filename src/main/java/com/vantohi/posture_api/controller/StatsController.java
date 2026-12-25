package com.vantohi.posture_api.controller;

import java.time.LocalDate;
import java.util.List;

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

    // Ziua 12: GET /api/stats/days?from=2027-01-04&to=2027-01-10
    // -> o listă cu câte un element pentru fiecare zi (graficul pe 7 zile face 1 cerere în loc de 7)
    @GetMapping("/api/stats/days")
    public List<DailyStatsResponse> days(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return statsService.getStatsForDays(from, to);
    }
}
