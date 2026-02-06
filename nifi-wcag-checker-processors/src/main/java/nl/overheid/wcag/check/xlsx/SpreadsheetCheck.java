package nl.overheid.wcag.check.xlsx;

import nl.overheid.wcag.model.AccessibilityFinding;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.util.List;

/**
 * Interface voor toegankelijkheidschecks op spreadsheets (.xlsx).
 */
public interface SpreadsheetCheck {

    /** Unieke identifier voor deze check. */
    String getCheckId();

    /** Mensleesbare naam van de check. */
    String getDisplayName();

    /**
     * Voert de check uit op het werkboek.
     *
     * @param workbook het te controleren werkboek
     * @return lijst van bevindingen (kan leeg zijn)
     */
    List<AccessibilityFinding> check(XSSFWorkbook workbook);
}
