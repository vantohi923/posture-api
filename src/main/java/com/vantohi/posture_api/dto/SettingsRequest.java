package com.vantohi.posture_api.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

// Ziua 7: { "alertAfterSeconds": 5 }
public record SettingsRequest(

        @Min(value = 1, message = "alertAfterSeconds trebuie sa fie cel putin 1")
        @Max(value = 600, message = "alertAfterSeconds trebuie sa fie cel mult 600")
        int alertAfterSeconds
) {
}
