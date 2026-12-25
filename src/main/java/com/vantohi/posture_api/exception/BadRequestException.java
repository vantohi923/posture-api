package com.vantohi.posture_api.exception;

// Ziua 12: cererea are o problemă pe care o verific eu în cod (ex. intervalul de zile e greșit) -> 400
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
