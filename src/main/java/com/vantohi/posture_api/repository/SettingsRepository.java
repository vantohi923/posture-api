package com.vantohi.posture_api.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.vantohi.posture_api.model.Settings;

public interface SettingsRepository extends JpaRepository<Settings, Long> {
}
