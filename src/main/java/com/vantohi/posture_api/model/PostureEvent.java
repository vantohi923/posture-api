package com.vantohi.posture_api.model;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

// Ziua 4: un eveniment = o perioadă petrecută în aceeași postură.
// Exemplu: "cocosat", începând de la 14:32:05, timp de 42 de secunde.
@Entity
@Table(name = "posture_events")
public class PostureEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Multe evenimente aparțin unei singure sesiuni.
    // În tabel apare coloana session_id (cheie străină spre tabelul sessions).
    @ManyToOne(optional = false)
    @JoinColumn(name = "session_id")
    @JsonIgnore   // nu pun toată sesiunea în JSON-ul fiecărui eveniment
    private Session session;

    private String posture;   // "drept", "cocosat" sau "aplecat"

    private LocalDateTime startedAt;

    private int durationSeconds;

    public PostureEvent() {
    }

    public PostureEvent(Session session, String posture, LocalDateTime startedAt, int durationSeconds) {
        this.session = session;
        this.posture = posture;
        this.startedAt = startedAt;
        this.durationSeconds = durationSeconds;
    }

    public Long getId() {
        return id;
    }

    public Session getSession() {
        return session;
    }

    public String getPosture() {
        return posture;
    }

    public LocalDateTime getStartedAt() {
        return startedAt;
    }

    public int getDurationSeconds() {
        return durationSeconds;
    }
}
