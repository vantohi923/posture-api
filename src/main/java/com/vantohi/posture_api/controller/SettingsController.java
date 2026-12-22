package com.vantohi.posture_api.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.vantohi.posture_api.dto.SettingsRequest;
import com.vantohi.posture_api.model.Settings;
import com.vantohi.posture_api.service.SettingsService;

import jakarta.validation.Valid;

// Ziua 7
@RestController
@RequestMapping("/api/settings")
public class SettingsController {

    private final SettingsService settingsService;

    public SettingsController(SettingsService settingsService) {
        this.settingsService = settingsService;
    }

    // GET /api/settings  -> { "id": 1, "alertAfterSeconds": 3 }
    @GetMapping
    public Settings get() {
        return settingsService.getSettings();
    }

    // PUT /api/settings  cu { "alertAfterSeconds": 5 }  (PUT = înlocuiesc valoarea)
    @PutMapping
    public Settings update(@Valid @RequestBody SettingsRequest request) {
        return settingsService.updateSettings(request);
    }
}
