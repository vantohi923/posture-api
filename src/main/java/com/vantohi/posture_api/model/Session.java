package com.vantohi.posture_api.model;

import java.time.LocalDateTime;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

// Ziua 3: o sesiune = o perioadă în care app.py a rulat (de la pornire până la oprire).
// @Entity = Hibernate face din clasa asta un tabel, iar din fiecare obiect un rând.
@Entity
@Table(name = "sessions")
public class Session {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)   // baza de date dă singură id-ul: 1, 2, 3...
    private Long id;

    private LocalDateTime startedAt;

    private LocalDateTime endedAt;   // null cât timp sesiunea e încă deschisă

    // Hibernate are nevoie de un constructor fără parametri
    public Session() {
    }

    public Long getId() {
        return id;
    }

    public LocalDateTime getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(LocalDateTime startedAt) {
        this.startedAt = startedAt;
    }

    public LocalDateTime getEndedAt() {
        return endedAt;
    }

    public void setEndedAt(LocalDateTime endedAt) {
        this.endedAt = endedAt;
    }

    public boolean isEnded() {
        return endedAt != null;
    }
}
