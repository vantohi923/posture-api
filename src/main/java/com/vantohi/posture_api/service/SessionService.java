package com.vantohi.posture_api.service;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vantohi.posture_api.exception.NotFoundException;
import com.vantohi.posture_api.exception.SessionEndedException;
import com.vantohi.posture_api.model.Session;
import com.vantohi.posture_api.repository.SessionRepository;

// Ziua 3: regulile pentru sesiuni.
@Service
public class SessionService {

    private final SessionRepository sessionRepository;

    // Injectare prin constructor: Spring îmi dă singur repository-ul
    public SessionService(SessionRepository sessionRepository) {
        this.sessionRepository = sessionRepository;
    }

    public Session startSession() {
        Session session = new Session();
        session.setStartedAt(LocalDateTime.now());
        return sessionRepository.save(session);
    }

    public List<Session> getAllSessions() {
        return sessionRepository.findAllByOrderByStartedAtDesc();
    }

    public Session getSession(Long id) {
        // findById întoarce un Optional: „poate e, poate nu e”.
        // Dacă nu e, arunc excepția mea, care devine 404.
        return sessionRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Sesiunea " + id + " nu exista"));
    }

    // @Transactional = totul din metodă se face „ori tot, ori nimic” în baza de date
    @Transactional
    public Session endSession(Long id) {
        Session session = getSession(id);
        if (session.isEnded()) {
            throw new SessionEndedException(id);
        }
        session.setEndedAt(LocalDateTime.now());
        return sessionRepository.save(session);
    }
}
