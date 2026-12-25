package com.vantohi.posture_api.service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.vantohi.posture_api.dto.DailyStatsResponse;
import com.vantohi.posture_api.exception.BadRequestException;
import com.vantohi.posture_api.repository.PostureEventRepository;

// Ziua 6: statistici pe o zi: câte secunde ai stat în fiecare postură.
// Ziua 12: sumele le face baza de date (GROUP BY), Java doar le așază frumos în răspuns.
@Service
public class StatsService {

    // Cel mult 31 de zile într-o cerere, ca nimeni să nu ceară „toți anii” deodată
    public static final int MAX_DAYS = 31;

    private final PostureEventRepository postureEventRepository;

    public StatsService(PostureEventRepository postureEventRepository) {
        this.postureEventRepository = postureEventRepository;
    }

    // O singură zi = intervalul de la ziua X până la ziua X
    public DailyStatsResponse getDailyStats(LocalDate date) {
        return getStatsForDays(date, date).get(0);
    }

    // Statistici pentru fiecare zi din interval (de la from până la to, ambele incluse).
    // Exemplu: from = 10 ian, to = 12 ian -> o listă cu 3 elemente (10, 11, 12 ian).
    public List<DailyStatsResponse> getStatsForDays(LocalDate from, LocalDate to) {
        if (from.isAfter(to)) {
            throw new BadRequestException("Data 'from' trebuie sa fie inainte de 'to'");
        }
        long days = ChronoUnit.DAYS.between(from, to) + 1;
        if (days > MAX_DAYS) {
            throw new BadRequestException("Cel mult " + MAX_DAYS + " de zile intr-o cerere");
        }

        // 1. Pregătesc fiecare zi cu 0 la toate posturile (și zilele fără date apar în răspuns)
        Map<LocalDate, Map<String, Integer>> secondsPerDay = new LinkedHashMap<>();
        for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
            secondsPerDay.put(day, emptyPostures());
        }

        // 2. Un singur SELECT pentru tot intervalul: de la 00:00 din prima zi până la 00:00 de după ultima
        List<Object[]> rows = postureEventRepository.sumSecondsPerDayAndPosture(
                from.atStartOfDay(), to.plusDays(1).atStartOfDay());

        // 3. Pun rezultatele SQL la locul lor. Un rând = [ziua, postura, secunde]
        for (Object[] row : rows) {
            LocalDate day = (LocalDate) row[0];
            String posture = (String) row[1];
            int seconds = ((Number) row[2]).intValue();   // SUM întoarce un număr mare (Long); îl fac int
            secondsPerDay.get(day).put(posture, seconds);
        }

        // 4. Transform fiecare zi în răspunsul pe care îl știe deja dashboard-ul
        List<DailyStatsResponse> result = new ArrayList<>();
        for (Map.Entry<LocalDate, Map<String, Integer>> entry : secondsPerDay.entrySet()) {
            result.add(toResponse(entry.getKey(), entry.getValue()));
        }
        return result;
    }

    // Pornesc toate posturile de la 0. LinkedHashMap păstrează ordinea în care adaug cheile.
    private Map<String, Integer> emptyPostures() {
        Map<String, Integer> postures = new LinkedHashMap<>();
        postures.put("drept", 0);
        postures.put("cocosat", 0);
        postures.put("aplecat", 0);
        return postures;
    }

    private DailyStatsResponse toResponse(LocalDate date, Map<String, Integer> secondsPerPosture) {
        int totalSeconds = 0;
        for (int seconds : secondsPerPosture.values()) {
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
