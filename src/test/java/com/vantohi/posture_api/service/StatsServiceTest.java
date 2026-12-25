package com.vantohi.posture_api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.vantohi.posture_api.dto.DailyStatsResponse;
import com.vantohi.posture_api.exception.BadRequestException;
import com.vantohi.posture_api.repository.PostureEventRepository;

// Test UNITAR: repository-ul e fals (mock). Îi spun ce „rânduri SQL” să întoarcă
// și verific doar ce face Java cu ele (zilele lipsă, totalul, procentul).
@ExtendWith(MockitoExtension.class)
class StatsServiceTest {

    @Mock
    private PostureEventRepository postureEventRepository;

    @InjectMocks
    private StatsService statsService;

    private static final LocalDate DAY = LocalDate.of(2027, 1, 10);

    // Un rând ca cele întoarse de SELECT ... GROUP BY: [ziua, postura, secunde]
    private Object[] row(LocalDate day, String posture, long seconds) {
        return new Object[] { day, posture, seconds };
    }

    @Test
    void dailyStats_usesSqlSums_andComputesPercent() {
        List<Object[]> rows = new ArrayList<>();
        rows.add(row(DAY, "aplecat", 10));
        rows.add(row(DAY, "cocosat", 30));
        rows.add(row(DAY, "drept", 60));
        when(postureEventRepository.sumSecondsPerDayAndPosture(any(), any())).thenReturn(rows);

        DailyStatsResponse stats = statsService.getDailyStats(DAY);

        assertEquals(60, stats.secondsPerPosture().get("drept"));
        assertEquals(30, stats.secondsPerPosture().get("cocosat"));
        assertEquals(10, stats.secondsPerPosture().get("aplecat"));
        assertEquals(100, stats.totalSeconds());
        assertEquals(40.0, stats.badPosturePercent());   // (30 + 10) / 100
    }

    @Test
    void dailyStats_noEvents_returnsZeros() {
        when(postureEventRepository.sumSecondsPerDayAndPosture(any(), any())).thenReturn(List.of());

        DailyStatsResponse stats = statsService.getDailyStats(DAY);

        assertEquals(0, stats.totalSeconds());
        assertEquals(0, stats.secondsPerPosture().get("cocosat"));
        assertEquals(0.0, stats.badPosturePercent());   // fără împărțire la 0
    }

    @Test
    void statsForDays_includesDaysWithoutData() {
        List<Object[]> rows = new ArrayList<>();
        rows.add(row(DAY, "drept", 100));                  // doar prima zi are date
        when(postureEventRepository.sumSecondsPerDayAndPosture(any(), any())).thenReturn(rows);

        List<DailyStatsResponse> days = statsService.getStatsForDays(DAY, DAY.plusDays(2));

        assertEquals(3, days.size());                       // 10, 11, 12 ianuarie
        assertEquals(100, days.get(0).totalSeconds());
        assertEquals(0, days.get(1).totalSeconds());
        assertEquals(DAY.plusDays(2), days.get(2).date());
    }

    @Test
    void statsForDays_rejectsWrongInterval() {
        assertThrows(BadRequestException.class,
                () -> statsService.getStatsForDays(DAY, DAY.minusDays(1)));   // from după to
        assertThrows(BadRequestException.class,
                () -> statsService.getStatsForDays(DAY, DAY.plusDays(40)));   // prea multe zile
    }
}
