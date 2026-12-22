package com.vantohi.posture_api.repository;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.vantohi.posture_api.model.PostureEvent;

public interface PostureEventRepository extends JpaRepository<PostureEvent, Long> {

    // SELECT * FROM posture_events WHERE session_id = ? ORDER BY started_at
    List<PostureEvent> findBySessionIdOrderByStartedAt(Long sessionId);

    // SELECT * FROM posture_events WHERE started_at >= ? AND started_at < ?   (Ziua 6: statistici pe zi)
    List<PostureEvent> findByStartedAtGreaterThanEqualAndStartedAtLessThan(LocalDateTime from, LocalDateTime to);
}
