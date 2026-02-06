package nl.overheid.wcag.check;

import nl.overheid.wcag.model.AccessibilityFinding;
import org.apache.poi.xwpf.usermodel.XWPFDocument;

import java.util.List;

/**
 * Interface voor alle toegankelijkheidschecks.
 * Elke implementatie controleert een of meer WCAG-criteria
 * en levert bevindingen met locatie-informatie.
 */
public interface AccessibilityCheck {

    /**
     * Unieke identifier voor deze check.
     */
    String getCheckId();

    /**
     * Mensleesbare naam van de check.
     */
    String getDisplayName();

    /**
     * Voert de check uit op het document.
     *
     * @param document   het te controleren document
     * @param context    context met paragraph/table indices enz.
     * @return lijst van bevindingen (kan leeg zijn)
     */
    List<AccessibilityFinding> check(XWPFDocument document, DocumentContext context);
}
