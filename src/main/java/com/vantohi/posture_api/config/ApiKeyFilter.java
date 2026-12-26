package com.vantohi.posture_api.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

// Ziua 22: protecție cu cheie API.
//
// Un FILTRU rulează ÎNAINTE de controller, pentru fiecare cerere (ca un portar la intrare).
// Regula:
//   - GET (citire)                      -> liber: dashboard-ul trebuie să poată citi statisticile
//   - POST, PUT, PATCH, DELETE (scriere) -> doar cu headerul  X-API-Key: <cheia corectă>
//   - fără cheie sau cu cheie greșită    -> 401 Unauthorized, iar cererea NU ajunge la controller
//
// Cheia NU e scrisă în cod: vine din variabila de mediu API_KEY (vezi application.properties).
@Component
public class ApiKeyFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-API-Key";

    // Cheia folosită dacă nu e setată variabila API_KEY. E bună DOAR pe calculatorul meu.
    static final String LOCAL_KEY = "cheie-locala-doar-pentru-dezvoltare";

    // Metodele care modifică date
    private static final Set<String> WRITE_METHODS = Set.of("POST", "PUT", "PATCH", "DELETE");

    private static final Logger log = LoggerFactory.getLogger(ApiKeyFilter.class);

    private final byte[] expectedKey;
    private final String allowedOrigin;

    public ApiKeyFilter(@Value("${app.api-key}") String apiKey,
                        @Value("${app.cors.allowed-origin}") String allowedOrigin) {
        this.allowedOrigin = allowedOrigin;
        // O cheie goală ar însemna „oricine are voie”: prefer ca serverul să NU pornească deloc
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("Variabila API_KEY este goala: serverul nu porneste fara cheie.");
        }
        if (apiKey.equals(LOCAL_KEY)) {
            log.warn("Se foloseste cheia API locala. Pe un server real seteaza variabila de mediu API_KEY!");
        }
        this.expectedKey = apiKey.getBytes(StandardCharsets.UTF_8);
    }

    // Filtrul se aplică doar pe /api/**, și doar la metodele de scriere.
    // (OPTIONS = cererea de „verificare” CORS a browserului: trebuie să treacă fără cheie.)
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        boolean isApi = request.getRequestURI().startsWith("/api/");
        boolean isWrite = WRITE_METHODS.contains(request.getMethod());
        return !(isApi && isWrite);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String receivedKey = request.getHeader(HEADER);

        if (receivedKey != null && keysMatch(receivedKey)) {
            chain.doFilter(request, response);   // cheie bună: cererea merge mai departe, spre controller
            return;
        }

        // Cheie lipsă sau greșită: răspund eu, aici, cu 401 și același format de eroare ca restul API-ului
        log.warn("Cerere respinsa (cheie API lipsa sau gresita): {} {}", request.getMethod(), request.getRequestURI());
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        // CORS se aplică abia după filtru. Fără rândul de mai jos, browserul n-ar lăsa dashboard-ul
        // să citească răspunsul 401 și ar arăta doar o eroare CORS, fără mesajul nostru.
        if (allowedOrigin.equals(request.getHeader("Origin"))) {
            response.setHeader("Access-Control-Allow-Origin", allowedOrigin);
        }
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"error\":\"Cheie API lipsa sau gresita (headerul " + HEADER + ")\"}");
    }

    // MessageDigest.isEqual compară în timp CONSTANT: durează la fel indiferent unde diferă cheile.
    // Cu equals(), compararea se oprește la primul caracter diferit, iar cineva care măsoară timpul
    // răspunsului ar putea ghici cheia caracter cu caracter („timing attack”).
    private boolean keysMatch(String receivedKey) {
        return MessageDigest.isEqual(expectedKey, receivedKey.getBytes(StandardCharsets.UTF_8));
    }
}
