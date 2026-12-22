package com.vantohi.posture_api.service;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vantohi.posture_api.dto.PostureEventRequest;
import com.vantohi.posture_api.dto.PostureEventsRequest;
import com.vantohi.posture_api.exception.SessionEndedException;
import com.vantohi.posture_api.model.PostureEvent;
import com.vantohi.posture_api.model.Session;
import com.vantohi.posture_api.repository.PostureEventRepository;

// Ziua 4: regulile pentru evenimentele de postură.
@Service
public class PostureEventService {

    private final PostureEventRepository postureEventRepository;
    private final SessionService sessionService;

    public PostureEventService(PostureEventRepository postureEventRepository, SessionService sessionService) {
        this.postureEventRepository = postureEventRepository;
        this.sessionService = sessionService;
    }

    @Transactional
    public List<PostureEvent> addEvents(Long sessionId, PostureEventsRequest request) {
        Session session = sessionService.getSession(sessionId);   // 404 dacă nu există

        // Regula: nu adaug evenimente într-o sesiune închisă
        if (session.isEnded()) {
            throw new SessionEndedException(sessionId);
        }

        // Transform fiecare DTO primit într-o entitate
        List<PostureEvent> events = new ArrayList<>();
        for (PostureEventRequest item : request.events()) {
            events.add(new PostureEvent(session, item.posture(), item.startedAt(), item.durationSeconds()));
        }
        return postureEventRepository.saveAll(events);
    }

    public List<PostureEvent> getEvents(Long sessionId) {
        sessionService.getSession(sessionId);   // doar verific că există (altfel 404)
        return postureEventRepository.findBySessionIdOrderByStartedAt(sessionId);
    }
}
