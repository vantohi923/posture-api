package com.vantohi.posture_api.exception;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

// Ziua 5: un singur loc în care transform excepțiile în răspunsuri HTTP clare.
// Fără el, clientul ar primi un 500 cu un mesaj greu de înțeles.
// Toate erorile au aceeași formă: { "error": "mesaj" }
@RestControllerAdvice
public class GlobalExceptionHandler {

    // 404 Not Found: sesiunea cerută nu există
    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<Map<String, String>> handleNotFound(NotFoundException e) {
        return error(HttpStatus.NOT_FOUND, e.getMessage());
    }

    // 409 Conflict: cererea e corectă, dar nu se potrivește cu starea datelor (sesiune închisă)
    @ExceptionHandler(SessionEndedException.class)
    public ResponseEntity<Map<String, String>> handleSessionEnded(SessionEndedException e) {
        return error(HttpStatus.CONFLICT, e.getMessage());
    }

    // 400 Bad Request: datele nu trec de validare (@NotNull, @Pattern, @Positive...)
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleValidation(MethodArgumentNotValidException e) {
        FieldError firstError = e.getBindingResult().getFieldErrors().get(0);
        String message = firstError.getField() + ": " + firstError.getDefaultMessage();
        return error(HttpStatus.BAD_REQUEST, message);
    }

    // 400 Bad Request: JSON stricat sau un câmp de tip greșit (ex. "durationSeconds": "abc")
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> handleBadJson(HttpMessageNotReadableException e) {
        return error(HttpStatus.BAD_REQUEST, "JSON invalid");
    }

    // 400 Bad Request: parametru greșit în URL (ex. /api/sessions/abc sau ?date=ieri)
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, String>> handleBadParameter(MethodArgumentTypeMismatchException e) {
        return error(HttpStatus.BAD_REQUEST, "Parametru invalid: " + e.getName());
    }

    // 400 Bad Request: o regulă verificată în service (ex. ?from=... e după ?to=...)
    @ExceptionHandler(BadRequestException.class)
    public ResponseEntity<Map<String, String>> handleBadRequest(BadRequestException e) {
        return error(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    // 400 Bad Request: lipsește un parametru obligatoriu (ex. /api/stats/days fără ?from=...)
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<Map<String, String>> handleMissingParameter(MissingServletRequestParameterException e) {
        return error(HttpStatus.BAD_REQUEST, "Lipseste parametrul: " + e.getParameterName());
    }

    private ResponseEntity<Map<String, String>> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of("error", message));
    }
}
