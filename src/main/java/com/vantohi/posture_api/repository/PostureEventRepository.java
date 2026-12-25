package com.vantohi.posture_api.repository;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.vantohi.posture_api.model.PostureEvent;

public interface PostureEventRepository extends JpaRepository<PostureEvent, Long> {

    // SELECT * FROM posture_events WHERE session_id = ? ORDER BY started_at
    // (aici SQL-ul îl scrie Spring, din numele metodei)
    List<PostureEvent> findBySessionIdOrderByStartedAt(Long sessionId);

    // Ziua 12: statisticile le calculează BAZA DE DATE, nu Java.
    // nativeQuery = true -> e SQL adevărat (PostgreSQL), scris de mine, nu generat de Spring.
    // :from și :to sunt parametri (@Param) -> valorile nu se lipesc în text, deci nu există SQL injection.
    //
    // Un rând din rezultat = (ziua, postura, secunde), de exemplu:
    //   2027-01-10 | cocosat |   40
    //   2027-01-10 | drept   |  120
    //   2027-01-11 | drept   |  300
    @Query(value = """
            SELECT CAST(e.started_at AS DATE) AS stat_day,
                   e.posture                  AS posture,
                   SUM(e.duration_seconds)    AS seconds
            FROM posture_events e
            WHERE e.started_at >= :from
              AND e.started_at < :to
            GROUP BY CAST(e.started_at AS DATE), e.posture
            ORDER BY stat_day, posture
            """, nativeQuery = true)
    List<Object[]> sumSecondsPerDayAndPosture(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    // Ziua 13: șterg toate perioadele unei sesiuni cu o singură comandă DELETE
    // (în loc să le încarc pe toate în Java și să le șterg una câte una).
    // @Modifying = interogarea schimbă date (DELETE / UPDATE), nu doar citește.
    @Modifying
    @Query(value = "DELETE FROM posture_events WHERE session_id = :sessionId", nativeQuery = true)
    int deleteBySessionId(@Param("sessionId") Long sessionId);
}
