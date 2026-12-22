package com.vantohi.posture_api.dto;

import java.time.LocalDateTime;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

// DTO (Data Transfer Object) = forma datelor care vin în cerere, separată de entitate.
// record = clasă scurtă, doar cu date: Java scrie singur constructorul și getterii.
//
// Exemplu JSON:
// { "posture": "cocosat", "startedAt": "2027-01-10T14:32:05", "durationSeconds": 42 }
public record PostureEventRequest(

        @NotNull(message = "posture este obligatoriu")
        @Pattern(regexp = "drept|cocosat|aplecat", message = "posture trebuie sa fie drept, cocosat sau aplecat")
        String posture,

        @NotNull(message = "startedAt este obligatoriu")
        LocalDateTime startedAt,

        @Positive(message = "durationSeconds trebuie sa fie mai mare ca 0")
        int durationSeconds
) {
}
