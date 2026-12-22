package com.vantohi.posture_api.service;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.vantohi.posture_api.exception.NotFoundException;
import com.vantohi.posture_api.exception.SessionEndedException;
import com.vantohi.posture_api.model.Session;
import com.vantohi.posture_api.repository.SessionRepository;

// Test UNITAR: testez doar SessionService, fără bază de date și fără Spring.
// Repository-ul e un „mock” (o dublură falsă) căruia îi spun eu ce să răspundă.
@ExtendWith(MockitoExtension.class)
class SessionServiceTest {

    @Mock
    private SessionRepository sessionRepository;

    @InjectMocks   // creează SessionService și îi dă mock-ul de mai sus
    private SessionService sessionService;

    @Test
    void startSession_setsStartTime_andNoEndTime() {
        // save() întoarce exact obiectul primit
        when(sessionRepository.save(any(Session.class))).thenAnswer(call -> call.getArgument(0));

        Session session = sessionService.startSession();

        assertNotNull(session.getStartedAt());
        assertNull(session.getEndedAt());
    }

    @Test
    void getSession_unknownId_throwsNotFound() {
        when(sessionRepository.findById(999L)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> sessionService.getSession(999L));
    }

    @Test
    void endSession_alreadyEnded_throwsAndDoesNotSave() {
        Session ended = new Session();
        ended.setStartedAt(LocalDateTime.now().minusHours(1));
        ended.setEndedAt(LocalDateTime.now());
        when(sessionRepository.findById(1L)).thenReturn(Optional.of(ended));

        assertThrows(SessionEndedException.class, () -> sessionService.endSession(1L));
        verify(sessionRepository, never()).save(any());   // nu trebuie să salveze nimic
    }
}
