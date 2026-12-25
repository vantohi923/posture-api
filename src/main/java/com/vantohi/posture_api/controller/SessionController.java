package com.vantohi.posture_api.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.vantohi.posture_api.model.Session;
import com.vantohi.posture_api.model.SessionSummary;
import com.vantohi.posture_api.service.SessionService;

// Ziua 3: endpoint-urile pentru sesiuni. Controller-ul doar primește cererea și cheamă service-ul.
@RestController
@RequestMapping("/api/sessions")   // toate adresele din clasă încep cu /api/sessions
public class SessionController {

    private final SessionService sessionService;

    public SessionController(SessionService sessionService) {
        this.sessionService = sessionService;
    }

    // POST /api/sessions  -> 201 Created + sesiunea nouă
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Session start() {
        return sessionService.startSession();
    }

    // GET /api/sessions  -> lista sesiunilor, cele mai noi primele
    @GetMapping
    public List<Session> getAll() {
        return sessionService.getAllSessions();
    }

    // GET /api/sessions/5  -> {id} din adresă ajunge în parametrul id
    @GetMapping("/{id}")
    public Session getOne(@PathVariable Long id) {
        return sessionService.getSession(id);
    }

    // PATCH /api/sessions/5/end  -> închide sesiunea (PATCH = modific doar o parte din ea)
    @PatchMapping("/{id}/end")
    public Session end(@PathVariable Long id) {
        return sessionService.endSession(id);
    }

    // Ziua 13: GET /api/sessions/summary -> pentru fiecare sesiune: nr. de perioade, total, procent greșit
    // (adresa fixă /summary are prioritate față de /{id}, deci nu se încurcă)
    @GetMapping("/summary")
    public List<SessionSummary> getSummaries() {
        return sessionService.getSummaries();
    }

    // Ziua 13: DELETE /api/sessions/5 -> 204 No Content (șters, nu am ce trimite înapoi)
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        sessionService.deleteSession(id);
    }
}
