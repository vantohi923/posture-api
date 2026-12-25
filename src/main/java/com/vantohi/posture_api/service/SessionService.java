package com.vantohi.posture_api.service;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.vantohi.posture_api.exception.NotFoundException;
import com.vantohi.posture_api.exception.SessionEndedException;
import com.vantohi.posture_api.model.Session;
import com.vantohi.posture_api.model.SessionSummary;
import com.vantohi.posture_api.repository.PostureEventRepository;
import com.vantohi.posture_api.repository.SessionRepository;
import com.vantohi.posture_api.repository.SessionSummaryRepository;

// Ziua 3: regulile pentru sesiuni.
@Service
public class SessionService {

    private final SessionRepository sessionRepository;
    private final PostureEventRepository postureEventRepository;
    private final SessionSummaryRepository sessionSummaryRepository;

    // Injectare prin constructor: Spring îmi dă singur repository-urile
    public SessionService(SessionRepository sessionRepository,
                          PostureEventRepository postureEventRepository,
                          SessionSummaryRepository sessionSummaryRepository) {
        this.sessionRepository = sessionRepository;
        this.postureEventRepository = postureEventRepository;
        this.sessionSummaryRepository = sessionSummaryRepository;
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

    // Ziua 13: rezumatul fiecărei sesiuni, citit din VIEW-ul session_summary
    public List<SessionSummary> getSummaries() {
        return sessionSummaryRepository.findAllByOrderByStartedAtDesc();
    }

    // Ziua 13: șterg o sesiune împreună cu perioadele ei.
    // Sunt DOUĂ comenzi DELETE. @Transactional le leagă într-o singură TRANZACȚIE:
    //   - dacă ambele reușesc -> COMMIT (se salvează amândouă);
    //   - dacă a doua dă eroare -> ROLLBACK (se anulează și prima, nu rămân date pe jumătate șterse).
    // Ordinea contează: întâi copiii (posture_events), apoi părintele (sessions),
    // altfel cheia străină posture_events_session_id_fk ar refuza ștergerea.
    @Transactional
    public void deleteSession(Long id) {
        Session session = getSession(id);   // 404 dacă nu există
        postureEventRepository.deleteBySessionId(id);
        sessionRepository.delete(session);
    }
}
