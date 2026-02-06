package nl.overheid.wcag.standalone;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Controller voor het web dashboard.
 * Serveert de Thymeleaf-template met een upload-formulier en
 * interactieve rapportweergave.
 */
@Controller
public class DashboardController {

    @GetMapping("/")
    public String dashboard() {
        return "dashboard";
    }
}
