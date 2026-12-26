package com.vantohi.posture_api.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeIn;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import org.springframework.context.annotation.Configuration;

// Ziua 22: Swagger UI (/swagger-ui.html) află că API-ul folosește o cheie în headerul X-API-Key.
// Apare butonul „Authorize”: scriu cheia o singură dată, iar Swagger o trimite la fiecare cerere.
@Configuration
@OpenAPIDefinition(
        info = @Info(title = "posture-api", description = "Scrierile (POST, PUT, PATCH, DELETE) cer headerul X-API-Key"),
        security = @SecurityRequirement(name = "apiKey"))
@SecurityScheme(name = "apiKey", type = SecuritySchemeType.APIKEY, in = SecuritySchemeIn.HEADER,
        paramName = ApiKeyFilter.HEADER)
public class OpenApiConfig {
}
