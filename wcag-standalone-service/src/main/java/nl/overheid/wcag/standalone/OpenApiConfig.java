package nl.overheid.wcag.standalone;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI wcagOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("WCAG Toegankelijkheidscontrole API")
                        .version("4.0.0")
                        .description("""
                            REST API voor het geautomatiseerd controleren van .docx documenten
                            op WCAG 2.1 AA toegankelijkheidsrichtlijnen.

                            18 checks, 22 WCAG-criteria, met locatie-informatie per bevinding.

                            Onderdeel van het WCAG-toegankelijkheidsproject voor de Nederlandse overheid.
                            """)
                        .license(new License()
                                .name("EUPL-1.2")
                                .url("https://opensource.org/license/EUPL-1.2")));
    }
}
