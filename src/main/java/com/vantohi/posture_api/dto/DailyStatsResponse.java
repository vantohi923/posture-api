package com.vantohi.posture_api.dto;

import java.time.LocalDate;
import java.util.Map;

// Ziua 6: răspunsul de la /api/stats/daily
// { "date": "2027-01-10", "secondsPerPosture": { "drept": 3000, "cocosat": 820, "aplecat": 140 },
//   "totalSeconds": 3960, "badPosturePercent": 24.2 }
public record DailyStatsResponse(
        LocalDate date,
        Map<String, Integer> secondsPerPosture,
        int totalSeconds,
        double badPosturePercent
) {
}
