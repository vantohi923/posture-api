package com.vantohi.posture_api.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.vantohi.posture_api.model.SessionSummary;

// Ziua 13: citesc din view-ul session_summary la fel ca dintr-o tabelă
public interface SessionSummaryRepository extends JpaRepository<SessionSummary, Long> {

    // SELECT * FROM session_summary ORDER BY started_at DESC
    List<SessionSummary> findAllByOrderByStartedAtDesc();
}
