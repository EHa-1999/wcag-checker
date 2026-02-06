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
 * Writes WCAG findings as Word annotations (comments) into the document.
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
     * Adds findings as comments to the document.
     *
     * @param inputStream    the original document
     * @param report         the report with findings
     * @param outputStream   the output with annotations
     * @throws IOException on read/write errors
     */
    public void annotate(InputStream inputStream, AccessibilityReport report,
                          OutputStream outputStream) throws IOException {

        try (XWPFDocument document = new XWPFDocument(inputStream)) {

            // Create the comments container if it doesn't exist
            XWPFComments comments = document.createComments();

            // Sort findings by paragraph index zodat we ze gegroepeerd
            // kunnen verwerken
            Map<Integer, List<AccessibilityFinding>> findingsByParagraph =
                    groupFindingsByParagraph(report);

            // Document-level findings go to the first paragraph
            List<AccessibilityFinding> docFindings = report.getDocumentLevelFindings();
            if (!docFindings.isEmpty() && !document.getParagraphs().isEmpty()) {
                findingsByParagraph
                        .computeIfAbsent(0, k -> new ArrayList<>())
                        .addAll(0, docFindings); // Voeg toe aan het begin
            }

            // Now place comments
            BigInteger commentId = BigInteger.ZERO;
            List<XWPFParagraph> paragraphs = document.getParagraphs();

            for (Map.Entry<Integer, List<AccessibilityFinding>> entry
                    : findingsByParagraph.entrySet()) {

                int paraIdx = entry.getKey();
                if (paraIdx < 0 || paraIdx >= paragraphs.size()) continue;

                XWPFParagraph targetParagraph = paragraphs.get(paraIdx);
                List<AccessibilityFinding> paraFindings = entry.getValue();

                // Combine multiple findings for the same paragraph in één comment
                // if more than 3, otherwise individual comments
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

            // Add a summary comment at the beginning of the document
            if (!report.getFindings().isEmpty() && !paragraphs.isEmpty()) {
                String summaryText = buildSummaryAnnotation(report);
                addComment(document, comments, paragraphs.get(0), commentId, summaryText);
            }

            document.write(outputStream);
        }
    }

    /**
     * Adds a comment to a specific paragraph via the low-level XML API.
     */
    private void addComment(XWPFDocument document, XWPFComments commentsContainer,
                             XWPFParagraph paragraph, BigInteger commentId,
                             String commentText) {

        // 1. Create the comment object in the comments part
        XWPFComment comment = commentsContainer.createComment(commentId);
        CTComment ctComment = comment.getCtComment();
        ctComment.setAuthor(AUTHOR);
        ctComment.setInitials(AUTHOR_INITIALS);
        ctComment.setDate(java.util.Calendar.getInstance());

        // Add the text as a paragraph in the comment
        CTP commentParagraph = ctComment.addNewP();
        CTR commentRun = commentParagraph.addNewR();

        // Split on newlines for formatting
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

        // 2. Add commentRangeStart and commentRangeEnd to the paragraph
        CTP ctp = paragraph.getCTP();

        // CommentRangeStart at the beginning
        CTMarkupRange rangeStart = ctp.addNewCommentRangeStart();
        rangeStart.setId(commentId);

        // CommentRangeEnd at the end
        CTMarkupRange rangeEnd = ctp.addNewCommentRangeEnd();
        rangeEnd.setId(commentId);

        // CommentReference in a run (required to make the comment visible)
        CTR refRun = ctp.addNewR();
        CTMarkup commentRef = refRun.addNewCommentReference();
        commentRef.setId(commentId);
    }

    /**
     * Groups findings by paragraph index.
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
                    // For tables: find the paragraph just before the table
                    // (or the body element index as fallback)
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
     * Builds a combined annotation for multiple findings at the same location.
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
     * Builds a summary annotation for the top of the document.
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
