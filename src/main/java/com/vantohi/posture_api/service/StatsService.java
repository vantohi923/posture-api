package com.vantohi.posture_api.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.vantohi.posture_api.dto.DailyStatsResponse;
import com.vantohi.posture_api.model.PostureEvent;
import com.vantohi.posture_api.repository.PostureEventRepository;

// Ziua 6: statistici pe o zi: câte secunde ai stat în fiecare postură.
@Service
public class StatsService {

    private final PostureEventRepository postureEventRepository;

    public StatsService(PostureEventRepository postureEventRepository) {
        this.postureEventRepository = postureEventRepository;
    }

    public DailyStatsResponse getDailyStats(LocalDate date) {
        // Ziua întreagă: de la 00:00 inclusiv până la 00:00 a zilei următoare (exclusiv)
        LocalDateTime from = date.atStartOfDay();
        LocalDateTime to = date.plusDays(1).atStartOfDay();
        List<PostureEvent> events =
                postureEventRepository.findByStartedAtGreaterThanEqualAndStartedAtLessThan(from, to);

        // Pornesc toate posturile de la 0, ca să apară în răspuns chiar dacă nu au evenimente.
        // LinkedHashMap păstrează ordinea în care adaug cheile.
        Map<String, Integer> secondsPerPosture = new LinkedHashMap<>();
        secondsPerPosture.put("drept", 0);
        secondsPerPosture.put("cocosat", 0);
        secondsPerPosture.put("aplecat", 0);

        int totalSeconds = 0;
        for (PostureEvent event : events) {
            String posture = event.getPosture();
            int seconds = event.getDurationSeconds();
            secondsPerPosture.put(posture, secondsPerPosture.getOrDefault(posture, 0) + seconds);
            totalSeconds += seconds;
        }

        // Procentul de postură greșită = (total - drept) / total * 100, rotunjit la o zecimală
        double badPosturePercent = 0;
        if (totalSeconds > 0) {
            int badSeconds = totalSeconds - secondsPerPosture.get("drept");
            badPosturePercent = Math.round(badSeconds * 1000.0 / totalSeconds) / 10.0;
        }

        return new DailyStatsResponse(date, secondsPerPosture, totalSeconds, badPosturePercent);
    }
}
