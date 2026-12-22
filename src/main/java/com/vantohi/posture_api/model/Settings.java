package com.vantohi.posture_api.model;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

// Ziua 7: setările aplicației. În tabel există un singur rând, cu id = 1.
@Entity
@Table(name = "settings")
public class Settings {

    public static final long SINGLE_ID = 1L;
    public static final int DEFAULT_ALERT_AFTER_SECONDS = 3;

    @Id
    private Long id;   // fără @GeneratedValue: id-ul îl pun eu (mereu 1)

    private int alertAfterSeconds;   // după câte secunde de postură greșită apare alerta

    public Settings() {
    }

    public Settings(Long id, int alertAfterSeconds) {
        this.id = id;
        this.alertAfterSeconds = alertAfterSeconds;
    }

    public Long getId() {
        return id;
    }

    public int getAlertAfterSeconds() {
        return alertAfterSeconds;
    }

    public void setAlertAfterSeconds(int alertAfterSeconds) {
        this.alertAfterSeconds = alertAfterSeconds;
    }
}
