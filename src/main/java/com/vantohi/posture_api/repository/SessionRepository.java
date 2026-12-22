package com.vantohi.posture_api.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.vantohi.posture_api.model.Session;

// JpaRepository îmi dă gata făcute: save, findById, findAll, deleteById...
// Spring scrie singur implementarea și SQL-ul.
public interface SessionRepository extends JpaRepository<Session, Long> {

    // Spring citește numele metodei și construiește interogarea:
    // SELECT * FROM sessions ORDER BY started_at DESC
    List<Session> findAllByOrderByStartedAtDesc();
}
