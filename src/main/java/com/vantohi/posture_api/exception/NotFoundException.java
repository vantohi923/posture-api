package com.vantohi.posture_api.exception;

// Ziua 5: aruncată când caut ceva care nu există (ex. sesiunea 999) -> răspuns 404
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }
}
