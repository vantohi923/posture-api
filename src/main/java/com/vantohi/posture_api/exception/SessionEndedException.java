package com.vantohi.posture_api.exception;

// Ziua 5: aruncată când încerc să modific o sesiune deja închisă -> răspuns 409 (Conflict)
public class SessionEndedException extends RuntimeException {

    public SessionEndedException(Long sessionId) {
        super("Sesiunea " + sessionId + " este deja inchisa");
    }
}
