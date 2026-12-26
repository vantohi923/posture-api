package com.vantohi.posture_api;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.vantohi.posture_api.config.ApiKeyFilter;

// Ziua 22: testele pentru cheia API (config/ApiKeyFilter.java).
// Cheia corectă în teste este "cheie-de-test" (src/test/resources/application.properties).
@SpringBootTest
@AutoConfigureMockMvc
class ApiKeyTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void write_withoutKey_returns401() throws Exception {
        mockMvc.perform(post("/api/sessions"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value(containsString("X-API-Key")));

        mockMvc.perform(delete("/api/sessions/1"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void write_withWrongKey_returns401() throws Exception {
        mockMvc.perform(put("/api/settings")
                        .header(ApiKeyFilter.HEADER, "cheie-ghicita")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"alertAfterSeconds\": 7}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void write_withCorrectKey_works() throws Exception {
        mockMvc.perform(post("/api/sessions").header(ApiKeyFilter.HEADER, "cheie-de-test"))
                .andExpect(status().isCreated());
    }

    @Test
    void read_withoutKey_isAllowed() throws Exception {
        // Citirile rămân libere: dashboard-ul le face fără cheie
        mockMvc.perform(get("/api/settings"))
                .andExpect(status().isOk());
    }

    @Test
    void corsPreflight_passesWithoutKey_and401IsReadableByDashboard() throws Exception {
        // 1. Browserul întreabă întâi (OPTIONS) dacă are voie să trimită PUT cu headerul X-API-Key
        mockMvc.perform(options("/api/settings")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "PUT")
                        .header("Access-Control-Request-Headers", "content-type,x-api-key"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));

        // 2. Un PUT cu cheie greșită primește 401 CU antetul CORS -> dashboard-ul poate afișa mesajul
        mockMvc.perform(put("/api/settings")
                        .header("Origin", "http://localhost:5173")
                        .header(ApiKeyFilter.HEADER, "gresita")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"alertAfterSeconds\": 7}"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
    }

    @Test
    void health_showsOnlyStatus_noDetails() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(content().string(not(containsString("diskSpace"))));
    }
}
