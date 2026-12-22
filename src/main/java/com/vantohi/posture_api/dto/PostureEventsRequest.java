package com.vantohi.posture_api.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

// Python poate trimite mai multe evenimente deodată (un „lot”), într-o singură cerere:
// { "events": [ {...}, {...} ] }
// @Valid în fața tipului = verifică și fiecare eveniment din listă.
public record PostureEventsRequest(

        @NotEmpty(message = "events nu poate fi gol")
        List<@Valid PostureEventRequest> events
) {
}
