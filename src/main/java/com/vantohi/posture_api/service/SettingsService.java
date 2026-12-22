package com.vantohi.posture_api.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vantohi.posture_api.dto.SettingsRequest;
import com.vantohi.posture_api.model.Settings;
import com.vantohi.posture_api.repository.SettingsRepository;

// Ziua 7: setările (pragul alertei). app.py le citește la pornire.
@Service
public class SettingsService {

    private final SettingsRepository settingsRepository;

    public SettingsService(SettingsRepository settingsRepository) {
        this.settingsRepository = settingsRepository;
    }

    @Transactional
    public Settings getSettings() {
        // Prima dată tabelul e gol, așa că creez rândul cu valoarea implicită (3 secunde)
        return settingsRepository.findById(Settings.SINGLE_ID)
                .orElseGet(() -> settingsRepository.save(
                        new Settings(Settings.SINGLE_ID, Settings.DEFAULT_ALERT_AFTER_SECONDS)));
    }

    @Transactional
    public Settings updateSettings(SettingsRequest request) {
        Settings settings = getSettings();
        settings.setAlertAfterSeconds(request.alertAfterSeconds());
        return settingsRepository.save(settings);
    }
}
