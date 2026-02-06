package nl.overheid.wcag.check.pptx;

import nl.overheid.wcag.model.AccessibilityFinding;
import org.apache.poi.xslf.usermodel.XMLSlideShow;

import java.util.List;

/**
 * Interface voor toegankelijkheidschecks op presentaties (.pptx).
 */
public interface PresentationCheck {

    /** Unieke identifier voor deze check. */
    String getCheckId();

    /** Mensleesbare naam van de check. */
    String getDisplayName();

    /**
     * Voert de check uit op de presentatie.
     *
     * @param slideShow de te controleren presentatie
     * @return lijst van bevindingen (kan leeg zijn)
     */
    List<AccessibilityFinding> check(XMLSlideShow slideShow);
}
