package com.vantohi.posture_api.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

// CORS (Cross-Origin Resource Sharing) pentru dashboard-ul React.
//
// Browserul blochează implicit cererile de pe un „site” pe altul:
// pagina vine de la http://localhost:5173 (Vite), dar datele de la http://localhost:8080 (acest server).
// Aici îi spun browserului: „dashboard-ul de pe 5173 are voie să-mi ceară date”.
@Configuration
public class CorsConfig implements WebMvcConfigurer {

    // Adresa dashboard-ului, din application.properties (pe AWS va fi adresa reală a site-ului)
    @Value("${app.cors.allowed-origin}")
    private String allowedOrigin;

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOrigins(allowedOrigin)
                .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE")
                // Ziua 22: browserul trimite headerul cu cheia doar dacă serverul spune că îl acceptă
                .allowedHeaders("Content-Type", ApiKeyFilter.HEADER);
    }
}
