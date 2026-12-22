package com.vantohi.posture_api.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.vantohi.posture_api.dto.PostureEventsRequest;
import com.vantohi.posture_api.model.PostureEvent;
import com.vantohi.posture_api.service.PostureEventService;

import jakarta.validation.Valid;

// Ziua 4: evenimentele aparțin unei sesiuni, de aceea adresa le pune „sub” sesiune.
@RestController
@RequestMapping("/api/sessions/{sessionId}/events")
public class PostureEventController {

    private final PostureEventService postureEventService;

    public PostureEventController(PostureEventService postureEventService) {
        this.postureEventService = postureEventService;
    }

    // POST /api/sessions/5/events
    // @RequestBody = JSON-ul din cerere devine obiect Java
    // @Valid       = verifică regulile din DTO; dacă nu trec -> 400 (vezi GlobalExceptionHandler)
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public List<PostureEvent> add(@PathVariable Long sessionId, @Valid @RequestBody PostureEventsRequest request) {
        return postureEventService.addEvents(sessionId, request);
    }

    // GET /api/sessions/5/events
    @GetMapping
    public List<PostureEvent> getAll(@PathVariable Long sessionId) {
        return postureEventService.getEvents(sessionId);
    }
}
