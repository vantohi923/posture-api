package com.vantohi.posture_api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;
import com.vantohi.posture_api.config.ApiKeyFilter;

// Ziua 14: teste pentru partea de BAZĂ DE DATE: migrările Flyway, constrângerile,
// interogarea cu GROUP BY, view-ul cu LEFT JOIN și ștergerea în tranzacție.
// Folosesc date din februarie 2027, ca să nu se amestece cu datele din ApiIntegrationTest.
@SpringBootTest
@AutoConfigureMockMvc
class DatabaseTest {

    // Ziua 22: scrierile cer cheia API (aceeași ca în src/test/resources/application.properties)
    private static final String API_KEY = "cheie-de-test";

    @Autowired
    private MockMvc mockMvc;

    // JdbcTemplate = trimit SQL direct la bază, ocolind Java/validarea (ca un „psql” din test)
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private long startSession() throws Exception {
        String json = mockMvc.perform(post("/api/sessions").header(ApiKeyFilter.HEADER, API_KEY))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.id")).longValue();
    }

    private void addEvents(long sessionId, String eventsJson) throws Exception {
        mockMvc.perform(post("/api/sessions/" + sessionId + "/events").header(ApiKeyFilter.HEADER, API_KEY)
                        .contentType(MediaType.APPLICATION_JSON).content(eventsJson))
                .andExpect(status().isCreated());
    }

    // Din lista JSON a rezumatelor, valoarea câmpului `name` pentru sesiunea cu id-ul dat
    private Number field(String json, long sessionId, String name) {
        List<Number> values = JsonPath.read(json, "$[?(@.id == " + sessionId + ")]." + name);
        return values.get(0);
    }

    @Test
    void flyway_createdTablesView_andDefaultSettings() {
        // Migrările V1, V2, V3 au rulat
        Integer migrations = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM flyway_schema_history WHERE type = 'SQL' AND success = TRUE", Integer.class);
        assertEquals(3, migrations);

        // V1 a inserat rândul de setări
        Integer alert = jdbcTemplate.queryForObject(
                "SELECT alert_after_seconds FROM settings WHERE id = 1", Integer.class);
        assertEquals(3, alert);
    }

    @Test
    void checkConstraints_rejectBadDataWrittenDirectlyInDatabase() throws Exception {
        long id = startSession();

        // Postură necunoscută -> posture_events_posture_ck
        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(
                "INSERT INTO posture_events (session_id, posture, started_at, duration_seconds) "
                        + "VALUES (?, 'culcat', CURRENT_TIMESTAMP, 5)", id));

        // Durată negativă -> posture_events_duration_ck
        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(
                "INSERT INTO posture_events (session_id, posture, started_at, duration_seconds) "
                        + "VALUES (?, 'drept', CURRENT_TIMESTAMP, -5)", id));

        // Sesiune care nu există -> cheia străină posture_events_session_id_fk
        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(
                "INSERT INTO posture_events (session_id, posture, started_at, duration_seconds) "
                        + "VALUES (999999, 'drept', CURRENT_TIMESTAMP, 5)"));

        // Prag de alertă în afara intervalului 1-600 -> settings_alert_ck
        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(
                "UPDATE settings SET alert_after_seconds = 0 WHERE id = 1"));
    }

    @Test
    void statsDays_groupsByDayInSql_andFillsEmptyDays() throws Exception {
        long id = startSession();
        addEvents(id, """
                { "events": [
                    { "posture": "drept",   "startedAt": "2027-02-01T09:00:00", "durationSeconds": 100 },
                    { "posture": "cocosat", "startedAt": "2027-02-01T09:01:40", "durationSeconds": 50 },
                    { "posture": "drept",   "startedAt": "2027-02-01T23:59:00", "durationSeconds": 50 },
                    { "posture": "aplecat", "startedAt": "2027-02-03T10:00:00", "durationSeconds": 30 }
                ] }
                """);

        mockMvc.perform(get("/api/stats/days").param("from", "2027-02-01").param("to", "2027-02-03"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                // 1 februarie: drept 100 + 50 (ambele perioade adunate de SUM), cocosat 50
                .andExpect(jsonPath("$[0].date").value("2027-02-01"))
                .andExpect(jsonPath("$[0].secondsPerPosture.drept").value(150))
                .andExpect(jsonPath("$[0].secondsPerPosture.cocosat").value(50))
                .andExpect(jsonPath("$[0].badPosturePercent").value(25.0))
                // 2 februarie: nicio perioadă, dar ziua apare cu 0
                .andExpect(jsonPath("$[1].totalSeconds").value(0))
                .andExpect(jsonPath("$[2].secondsPerPosture.aplecat").value(30));
    }

    @Test
    void statsDays_wrongInterval_returns400() throws Exception {
        mockMvc.perform(get("/api/stats/days").param("from", "2027-02-10").param("to", "2027-02-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());

        mockMvc.perform(get("/api/stats/days").param("from", "2027-02-10"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Lipseste parametrul: to"));
    }

    @Test
    void sessionSummary_view_countsEvents_andKeepsEmptySessions() throws Exception {
        long full = startSession();
        addEvents(full, """
                { "events": [
                    { "posture": "drept",   "startedAt": "2027-02-05T10:00:00", "durationSeconds": 120 },
                    { "posture": "cocosat", "startedAt": "2027-02-05T10:02:00", "durationSeconds": 40 }
                ] }
                """);
        long empty = startSession();   // sesiune fără nicio perioadă

        String json = mockMvc.perform(get("/api/sessions/summary"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        // Sesiunea cu date: 2 perioade, 160 s, 40 s greșit = 25%
        assertEquals(2, field(json, full, "eventCount").intValue());
        assertEquals(160, field(json, full, "totalSeconds").intValue());
        assertEquals(25.0, field(json, full, "badPosturePercent").doubleValue());

        // Sesiunea goală apare datorită LEFT JOIN, cu 0
        assertEquals(0, field(json, empty, "eventCount").intValue());
    }

    @Test
    void deleteSession_removesSessionAndItsEvents() throws Exception {
        long id = startSession();
        addEvents(id, """
                { "events": [ { "posture": "drept", "startedAt": "2027-02-07T10:00:00", "durationSeconds": 10 } ] }
                """);

        mockMvc.perform(delete("/api/sessions/" + id).header(ApiKeyFilter.HEADER, API_KEY))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/sessions/" + id))
                .andExpect(status().isNotFound());
        Integer left = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM posture_events WHERE session_id = ?", Integer.class, id);
        assertEquals(0, left);

        // A doua ștergere -> 404
        mockMvc.perform(delete("/api/sessions/" + id).header(ApiKeyFilter.HEADER, API_KEY))
                .andExpect(status().isNotFound());
    }
}
