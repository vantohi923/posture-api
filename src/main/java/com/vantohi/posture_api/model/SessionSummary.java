package com.vantohi.posture_api.model;

import java.time.LocalDateTime;

import org.hibernate.annotations.Immutable;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

// Ziua 13: un rând din VIEW-ul session_summary (vezi db/migration/V3__view_rezumat_sesiuni.sql).
// Pentru Java arată ca orice tabelă, dar datele sunt calculate de interogarea din view (LEFT JOIN + GROUP BY).
// @Immutable = doar citesc; Hibernate nu încearcă niciodată INSERT / UPDATE pe un view.
@Entity
@Immutable
@Table(name = "session_summary")
public class SessionSummary {

    @Id
    private Long id;   // id-ul sesiunii

    private LocalDateTime startedAt;
    private LocalDateTime endedAt;
    private long eventCount;     // câte perioade are sesiunea
    private long totalSeconds;   // cât a durat în total
    private long badSeconds;     // cât din timp a fost „cocosat” sau „aplecat”

    public SessionSummary() {
    }

    public Long getId() {
        return id;
    }

    public LocalDateTime getStartedAt() {
        return startedAt;
    }

    public LocalDateTime getEndedAt() {
        return endedAt;
    }

    public long getEventCount() {
        return eventCount;
    }

    public long getTotalSeconds() {
        return totalSeconds;
    }

    public long getBadSeconds() {
        return badSeconds;
    }

    // Apare în JSON ca "badPosturePercent" (Jackson folosește getter-ele). Ex: 40 din 160 s -> 25.0
    public double getBadPosturePercent() {
        if (totalSeconds == 0) {
            return 0;
        }
        return Math.round(badSeconds * 1000.0 / totalSeconds) / 10.0;
    }
}
