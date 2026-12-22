package com.vantohi.posture_api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.vantohi.posture_api.dto.DailyStatsResponse;
import com.vantohi.posture_api.model.PostureEvent;
import com.vantohi.posture_api.repository.PostureEventRepository;

@ExtendWith(MockitoExtension.class)
class StatsServiceTest {

    @Mock
    private PostureEventRepository postureEventRepository;

    @InjectMocks
    private StatsService statsService;

    @Test
    void dailyStats_sumsSecondsPerPosture_andComputesPercent() {
        LocalDateTime time = LocalDateTime.of(2027, 1, 10, 14, 0);
        when(postureEventRepository.findByStartedAtGreaterThanEqualAndStartedAtLessThan(any(), any()))
                .thenReturn(List.of(
                        new PostureEvent(null, "drept", time, 50),
                        new PostureEvent(null, "cocosat", time, 30),
                        new PostureEvent(null, "drept", time, 10),
                        new PostureEvent(null, "aplecat", time, 10)));

        DailyStatsResponse stats = statsService.getDailyStats(LocalDate.of(2027, 1, 10));

        assertEquals(60, stats.secondsPerPosture().get("drept"));
        assertEquals(30, stats.secondsPerPosture().get("cocosat"));
        assertEquals(10, stats.secondsPerPosture().get("aplecat"));
        assertEquals(100, stats.totalSeconds());
        assertEquals(40.0, stats.badPosturePercent());   // (30 + 10) / 100
    }

    @Test
    void dailyStats_noEvents_returnsZeros() {
        when(postureEventRepository.findByStartedAtGreaterThanEqualAndStartedAtLessThan(any(), any()))
                .thenReturn(List.of());

        DailyStatsResponse stats = statsService.getDailyStats(LocalDate.of(2027, 1, 10));

        assertEquals(0, stats.totalSeconds());
        assertEquals(0, stats.secondsPerPosture().get("cocosat"));
        assertEquals(0.0, stats.badPosturePercent());   // fără împărțire la 0
    }
}
