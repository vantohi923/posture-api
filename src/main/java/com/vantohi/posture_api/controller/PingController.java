package com.vantohi.posture_api.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

// Ziua 1: primul endpoint, verific rapid că serverul răspunde la cereri.
@RestController
public class PingController {

    // GET http://localhost:8080/api/ping  ->  "pong"
    @GetMapping("/api/ping")
    public String ping() {
        return "pong";
    }
}
