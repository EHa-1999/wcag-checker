package nl.overheid.wcag.annotation;

import nl.overheid.wcag.model.AccessibilityFinding;
import nl.overheid.wcag.model.AccessibilityReport;
import nl.overheid.wcag.model.ElementLocation;
import org.apache.poi.xwpf.usermodel.*;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.*;

import java.io.*;
import java.math.BigInteger;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Schrijft WCAG-bevindingen als Word-annotaties (comments) in het document.
 *
 * Elke bevinding met een locatie op paragraph- of table-niveau wordt
 * als comment aan de juiste paragraaf gekoppeld. Document-niveau bevindingen
 * worden als comment aan de eerste paragraaf gekoppeld.
 *
 * De annotaties bevatten:
 * - Severity level (ERROR/WARNING/INFO)
 * - WCAG-criterium en niveau
 * - Beschrijving van het probleem
 * - Aanbeveling voor oplossing
 */
public class DocumentAnnotator {

    private static final String AUTHOR = "WCAG Toegankelijkheidscontrole";
    private static final String AUTHOR_INITIALS = "WCAG";

    /**
     * Voegt bevindingen als comments toe aan het document.
     *
     * @param inputStream    het originele document
     * @param report         het rapport met bevindingen
     * @param outputStream   de output met annotaties
     * @throws IOException bij lees/schrijffouten
     */
    public void annotate(InputStream inputStream, AccessibilityReport report,
                          OutputStream outputStream) throws IOException {

        try (XWPFDocument document = new XWPFDocument(inputStream)) {

            // Maak de comments-container als die niet bestaat
            XWPFComments comments = document.createComments();

            // Sorteer bevindingen per paragraaf-index zodat we ze gegroepeerd
            // kunnen verwerken
            Map<Integer, List<AccessibilityFinding>> findingsByParagraph =
                    groupFindingsByParagraph(report);

            // Document-niveau bevindingen naar de eerste paragraaf
            List<AccessibilityFinding> docFindings = report.getDocumentLevelFindings();
            if (!docFindings.isEmpty() && !document.getParagraphs().isEmpty()) {
                findingsByParagraph
                        .computeIfAbsent(0, k -> new ArrayList<>())
                        .addAll(0, docFindings); // Voeg toe aan het begin
            }

            // Nu comments plaatsen
            BigInteger commentId = BigInteger.ZERO;
            List<XWPFParagraph> paragraphs = document.getParagraphs();

            for (Map.Entry<Integer, List<AccessibilityFinding>> entry
                    : findingsByParagraph.entrySet()) {

                int paraIdx = entry.getKey();
                if (paraIdx < 0 || paraIdx >= paragraphs.size()) continue;

                XWPFParagraph targetParagraph = paragraphs.get(paraIdx);
                List<AccessibilityFinding> paraFindings = entry.getValue();

                // Combineer meerdere bevindingen voor dezelfde paragraaf in één comment
                // als er meer dan 3 zijn, anders individuele comments
                if (paraFindings.size() > 3) {
                    String combinedText = buildCombinedAnnotation(paraFindings);
                    addComment(document, comments, targetParagraph, commentId, combinedText);
                    commentId = commentId.add(BigInteger.ONE);
                } else {
                    for (AccessibilityFinding finding : paraFindings) {
                        addComment(document, comments, targetParagraph,
                                commentId, finding.toAnnotationText());
                        commentId = commentId.add(BigInteger.ONE);
                    }
                }
            }

            // Voeg een samenvattingscomment toe aan het begin van het document
            if (!report.getFindings().isEmpty() && !paragraphs.isEmpty()) {
                String summaryText = buildSummaryAnnotation(report);
                addComment(document, comments, paragraphs.get(0), commentId, summaryText);
            }

            document.write(outputStream);
        }
    }

    /**
     * Voegt een comment toe aan een specifieke paragraaf via de low-level XML API.
     */
    private void addComment(XWPFDocument document, XWPFComments commentsContainer,
                             XWPFParagraph paragraph, BigInteger commentId,
                             String commentText) {

        // 1. Maak het comment-object in de comments part
        XWPFComment comment = commentsContainer.createComment(commentId);
        CTComment ctComment = comment.getCtComment();
        ctComment.setAuthor(AUTHOR);
        ctComment.setInitials(AUTHOR_INITIALS);
        ctComment.setDate(java.util.Calendar.getInstance());

        // Voeg de tekst toe als paragraaf in het comment
        CTP commentParagraph = ctComment.addNewP();
        CTR commentRun = commentParagraph.addNewR();

        // Split op newlines voor opmaak
        String[] lines = commentText.split("\n");
        for (int i = 0; i < lines.length; i++) {
            if (i > 0) {
                commentRun.addNewBr();
            }
            CTText text = commentRun.addNewT();
            text.setStringValue(lines[i]);
            text.setSpace(org.apache.xmlbeans.impl.values.XmlSpaceImpl
                    .forString("preserve"));
        }

        // 2. Voeg commentRangeStart en commentRangeEnd toe aan de paragraaf
        CTP ctp = paragraph.getCTP();

        // CommentRangeStart aan het begin
        CTMarkupRange rangeStart = ctp.addNewCommentRangeStart();
        rangeStart.setId(commentId);

        // CommentRangeEnd aan het einde
        CTMarkupRange rangeEnd = ctp.addNewCommentRangeEnd();
        rangeEnd.setId(commentId);

        // CommentReference in een run (nodig om het comment zichtbaar te maken)
        CTR refRun = ctp.addNewR();
        CTMarkup commentRef = refRun.addNewCommentReference();
        commentRef.setId(commentId);
    }

    /**
     * Groepeert bevindingen per paragraaf-index.
     */
    private Map<Integer, List<AccessibilityFinding>> groupFindingsByParagraph(
            AccessibilityReport report) {

        Map<Integer, List<AccessibilityFinding>> grouped = new TreeMap<>();

        for (AccessibilityFinding finding : report.getAnnotatableFindings()) {
            ElementLocation loc = finding.getLocation();
            int paraIdx = -1;

            switch (loc.getType()) {
                case PARAGRAPH:
                case IMAGE:
                    paraIdx = loc.getParagraphIndex() != null ? loc.getParagraphIndex() : -1;
                    break;
                case TABLE:
                case TABLE_CELL:
                    // Voor tabellen: zoek de paragraaf vlak voor de tabel
                    // (of de body element index als fallback)
                    paraIdx = loc.getBodyElementIndex() != null
                            ? loc.getBodyElementIndex() : -1;
                    break;
                default:
                    break;
            }

            if (paraIdx >= 0) {
                grouped.computeIfAbsent(paraIdx, k -> new ArrayList<>()).add(finding);
            }
        }

        return grouped;
    }

    /**
     * Bouwt een gecombineerde annotatie voor meerdere bevindingen op dezelfde locatie.
     */
    private String buildCombinedAnnotation(List<AccessibilityFinding> findings) {
        StringBuilder sb = new StringBuilder();
        sb.append("=== WCAG Toegankelijkheidscontrole ===\n");
        sb.append(findings.size()).append(" bevindingen op deze locatie:\n\n");

        for (int i = 0; i < findings.size(); i++) {
            AccessibilityFinding f = findings.get(i);
            sb.append(i + 1).append(". [").append(f.getSeverity()).append("] ");
            sb.append("WCAG ").append(f.getWcagCriterion()).append(": ");
            sb.append(f.getMessage());
            if (f.getSuggestion() != null) {
                sb.append("\n   → ").append(f.getSuggestion());
            }
            sb.append("\n\n");
        }

        return sb.toString();
    }

    /**
     * Bouwt een samenvatting-annotatie voor bovenaan het document.
     */
    private String buildSummaryAnnotation(AccessibilityReport report) {
        report.buildSummary();
        var summary = report.getSummary();

        StringBuilder sb = new StringBuilder();
        sb.append("═══ WCAG TOEGANKELIJKHEIDSRAPPORT ═══\n\n");
        sb.append("Totaal: ").append(summary.getTotalFindings()).append(" bevindingen\n");
        sb.append("  • Fouten: ").append(summary.getErrors()).append("\n");
        sb.append("  • Waarschuwingen: ").append(summary.getWarnings()).append("\n");
        sb.append("  • Informatie: ").append(summary.getInfos()).append("\n");
        sb.append("  • WCAG-criteria betrokken: ")
                .append(summary.getWcagCriteriaAffected()).append("\n\n");

        sb.append("Bevindingen per check:\n");
        for (Map.Entry<String, Long> entry : summary.getFindingsPerCheck().entrySet()) {
            sb.append("  • ").append(entry.getKey()).append(": ")
                    .append(entry.getValue()).append("\n");
        }

        sb.append("\nBekijk de overige opmerkingen in het document voor details.");
        return sb.toString();
    }
}
