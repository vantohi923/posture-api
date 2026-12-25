package com.vantohi.posture_api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

// Test de INTEGRARE: pornește toată aplicația (controller + service + repository + baza H2)
// și trimite cereri HTTP „de probă” cu MockMvc, fără să deschidă un port real.
@SpringBootTest
@AutoConfigureMockMvc
class ApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    // Pornesc o sesiune și întorc id-ul ei
    private long startSession() throws Exception {
        String json = mockMvc.perform(post("/api/sessions"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.id")).longValue();
    }

    @Test
    void ping_returnsPong() throws Exception {
        mockMvc.perform(get("/api/ping"))
                .andExpect(status().isOk());
    }

    @Test
    void cors_allowsDashboardOrigin_only() throws Exception {
        // Dashboard-ul de pe 5173 primește antetul care îi dă voie browserului să citească răspunsul
        mockMvc.perform(get("/api/ping").header("Origin", "http://localhost:5173"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));

        // Alt site nu are voie
        mockMvc.perform(get("/api/ping").header("Origin", "http://site-strain.com"))
                .andExpect(status().isForbidden());
    }

    @Test
    void fullFlow_startSession_addEvents_getStats_endSession() throws Exception {
        long id = startSession();

        String events = """
                { "events": [
                    { "posture": "drept",   "startedAt": "2027-01-10T10:00:00", "durationSeconds": 120 },
                    { "posture": "cocosat", "startedAt": "2027-01-10T10:02:00", "durationSeconds": 40 }
                ] }
                """;
        mockMvc.perform(post("/api/sessions/" + id + "/events")
                        .contentType(MediaType.APPLICATION_JSON).content(events))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.length()").value(2));

        mockMvc.perform(get("/api/stats/daily").param("date", "2027-01-10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.secondsPerPosture.drept").value(120))
                .andExpect(jsonPath("$.secondsPerPosture.cocosat").value(40))
                .andExpect(jsonPath("$.totalSeconds").value(160));

        mockMvc.perform(patch("/api/sessions/" + id + "/end"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.endedAt").isNotEmpty());

        // A doua închidere a aceleiași sesiuni -> 409 Conflict
        mockMvc.perform(patch("/api/sessions/" + id + "/end"))
                .andExpect(status().isConflict());
    }

    @Test
    void addEvents_invalidPosture_returns400() throws Exception {
        long id = startSession();
        String bad = """
                { "events": [ { "posture": "culcat", "startedAt": "2027-01-10T10:00:00", "durationSeconds": 5 } ] }
                """;

        mockMvc.perform(post("/api/sessions/" + id + "/events")
                        .contentType(MediaType.APPLICATION_JSON).content(bad))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());
    }

    @Test
    void unknownSession_returns404() throws Exception {
        mockMvc.perform(get("/api/sessions/999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Sesiunea 999999 nu exista"));
    }

    @Test
    void settings_defaultIs3_andCanBeChanged() throws Exception {
        mockMvc.perform(get("/api/settings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alertAfterSeconds").value(3));

        mockMvc.perform(put("/api/settings")
                        .contentType(MediaType.APPLICATION_JSON).content("{ \"alertAfterSeconds\": 5 }"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alertAfterSeconds").value(5));

        mockMvc.perform(put("/api/settings")
                        .contentType(MediaType.APPLICATION_JSON).content("{ \"alertAfterSeconds\": 0 }"))
                .andExpect(status().isBadRequest());

        // pun valoarea înapoi, ca să nu afecteze alte teste
        mockMvc.perform(put("/api/settings")
                .contentType(MediaType.APPLICATION_JSON).content("{ \"alertAfterSeconds\": 3 }"));
    }
}
