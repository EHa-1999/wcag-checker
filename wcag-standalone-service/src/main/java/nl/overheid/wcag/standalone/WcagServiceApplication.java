package nl.overheid.wcag.standalone;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * WCAG Toegankelijkheidscontrole — Standalone Service
 *
 * Zelfstandige REST API die .docx documenten controleert op WCAG 2.1 AA
 * toegankelijkheid. Gebruikt dezelfde 18 checks als de NiFi-processor,
 * maar draait als onafhankelijke Spring Boot applicatie.
 *
 * Endpoints:
 *   POST /api/check          — Controleer een document (JSON-rapport terug)
 *   POST /api/check/annotate — Controleer en annoteer (geannoteerd .docx terug)
 *   GET  /api/health         — Service status
 *   GET  /                   — Web dashboard
 *   GET  /swagger-ui.html    — OpenAPI documentatie
 */
@SpringBootApplication
public class WcagServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(WcagServiceApplication.class, args);
    }
}
