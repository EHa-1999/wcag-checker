package nl.overheid.wcag.check.pptx;

import nl.overheid.wcag.model.AccessibilityFinding;
import nl.overheid.wcag.model.ElementLocation;
import nl.overheid.wcag.model.MetadataProfile;
import org.apache.poi.ooxml.POIXMLProperties;
import org.apache.poi.xslf.usermodel.*;

import java.util.*;

/**
 * Configurable metadata check for presentations.
 */
class PptxMetadataCheckImpl implements PresentationCheck {

    private final MetadataProfile profile;

    PptxMetadataCheckImpl(MetadataProfile profile) {
        this.profile = profile != null ? profile : MetadataProfile.WCAG;
    }

    @Override public String getCheckId() { return "PPTX_METADATA_CHECK"; }
    @Override public String getDisplayName() { return "Presentatie metadata (" + profile.getDisplayName() + ")"; }

    @Override
    public List<AccessibilityFinding> check(XMLSlideShow slideShow) {
        List<AccessibilityFinding> findings = new ArrayList<>();
        POIXMLProperties.CoreProperties core = slideShow.getProperties().getCoreProperties();

        String title = core.getTitle();
        if (title == null || title.trim().isEmpty()) {
            findings.add(AccessibilityFinding.builder(getCheckId())
                    .error().wcag("2.4.2", "A")
                    .message("Presentatietitel ontbreekt in de bestandseigenschappen.")
                    .suggestion("Stel de titel in via Bestand > Info > Eigenschappen.")
                    .location(ElementLocation.document()).build());
        }

        String lang = core.getUnderlyingProperties().getLanguageProperty().orElse(null);
        if (lang == null || lang.trim().isEmpty()) {
            findings.add(AccessibilityFinding.builder(getCheckId())
                    .error().wcag("3.1.1", "A")
                    .message("Presentatietaal is niet ingesteld.")
                    .suggestion("Stel de taal in via de bestandseigenschappen.")
                    .location(ElementLocation.document()).build());
        }

        if (profile != MetadataProfile.WCAG) {
            checkMdtoField(findings, core.getCreator(), "Auteur");
            checkMdtoField(findings, core.getSubject(), "Onderwerp");
            checkMdtoField(findings, core.getKeywords(), "Trefwoorden");
        }
        if (profile == MetadataProfile.MDTO_UITGEBREID) {
            checkMdtoField(findings, core.getCategory(), "Categorie");
            checkMdtoField(findings, core.getDescription(), "Opmerkingen");
        }

        return findings;
    }

    private void checkMdtoField(List<AccessibilityFinding> findings, String value, String name) {
        if (value == null || value.trim().isEmpty()) {
            findings.add(AccessibilityFinding.builder(getCheckId())
                    .warning().wcag("MDTO", "-")
                    .message("Aanbevolen metadataveld '" + name + "' ontbreekt (profiel: " + profile.name() + ").")
                    .suggestion("Vul dit veld in via Bestand > Info > Eigenschappen.")
                    .location(ElementLocation.document()).build());
        }
    }
}

// ============================================================================

class PptxDocumentTitleCheckImpl implements PresentationCheck {
    @Override public String getCheckId() { return "PPTX_TITLE_CHECK"; }
    @Override public String getDisplayName() { return "Presentatietitel"; }

    @Override
    public List<AccessibilityFinding> check(XMLSlideShow slideShow) {
        String title = slideShow.getProperties().getCoreProperties().getTitle();
        if (title == null || title.trim().isEmpty()) {
            return List.of(AccessibilityFinding.builder(getCheckId())
                    .error().wcag("2.4.2", "A")
                    .message("Presentatietitel ontbreekt in de bestandseigenschappen.")
                    .suggestion("Stel de titel in via Bestand > Info > Eigenschappen.")
                    .location(ElementLocation.document()).build());
        }
        return List.of();
    }
}

// ============================================================================

class PptxDocumentLanguageCheckImpl implements PresentationCheck {
    @Override public String getCheckId() { return "PPTX_LANGUAGE_CHECK"; }
    @Override public String getDisplayName() { return "Presentatietaal"; }

    @Override
    public List<AccessibilityFinding> check(XMLSlideShow slideShow) {
        String lang = slideShow.getProperties().getCoreProperties()
                .getUnderlyingProperties().getLanguageProperty().orElse(null);
        if (lang == null || lang.trim().isEmpty()) {
            return List.of(AccessibilityFinding.builder(getCheckId())
                    .error().wcag("3.1.1", "A")
                    .message("Presentatietaal is niet ingesteld.")
                    .suggestion("Stel de taal in via de bestandseigenschappen.")
                    .location(ElementLocation.document()).build());
        }
        return List.of();
    }
}

// ============================================================================

/**
 * Checks if every slide has a title and detects duplicates.
 */
class PptxSlideTitleCheckImpl implements PresentationCheck {
    @Override public String getCheckId() { return "PPTX_SLIDE_TITLE_CHECK"; }
    @Override public String getDisplayName() { return "Diatitels"; }

    @Override
    public List<AccessibilityFinding> check(XMLSlideShow slideShow) {
        List<AccessibilityFinding> findings = new ArrayList<>();
        Map<String, Integer> titleCounts = new HashMap<>();
        List<XSLFSlide> slides = slideShow.getSlides();

        for (int i = 0; i < slides.size(); i++) {
            XSLFSlide slide = slides.get(i);
            int slideNum = i + 1;
            String title = extractSlideTitle(slide);

            if (title == null || title.trim().isEmpty()) {
                findings.add(AccessibilityFinding.builder(getCheckId())
                        .error().wcag("2.4.2", "A")
                        .message("Dia " + slideNum + " heeft geen titel.")
                        .suggestion("Voeg een titelplaceholder toe via Beeld > Diamodel "
                                + "of typ een titel in het titelvak.")
                        .location(ElementLocation.slide(slideNum, null)).build());
            } else {
                titleCounts.merge(title.trim().toLowerCase(), 1, Integer::sum);
            }
        }

        // Detect duplicates
        titleCounts.entrySet().stream()
                .filter(e -> e.getValue() > 1)
                .forEach(e -> findings.add(AccessibilityFinding.builder(getCheckId())
                        .warning().wcag("2.4.2", "A")
                        .message("Diatitel '" + e.getKey() + "' komt " + e.getValue()
                                + " keer voor. Unieke titels verbeteren de navigatie.")
                        .suggestion("Geef elke dia een unieke, beschrijvende titel.")
                        .location(ElementLocation.document()).build()));

        return findings;
    }

    private String extractSlideTitle(XSLFSlide slide) {
        for (XSLFShape shape : slide.getShapes()) {
            if (shape instanceof XSLFTextShape) {
                XSLFTextShape textShape = (XSLFTextShape) shape;
                if (textShape.isPlaceholder()) {
                    // Check for title placeholder types
                    org.apache.poi.sl.usermodel.Placeholder ph = textShape.getPlaceholder();
                    if (ph == org.apache.poi.sl.usermodel.Placeholder.TITLE
                            || ph == org.apache.poi.sl.usermodel.Placeholder.CENTERED_TITLE) {
                        return textShape.getText();
                    }
                }
            }
        }
        return null;
    }
}

// ============================================================================

/**
 * Checks alt text on all shapes in the presentation.
 */
class PptxAltTextCheckImpl implements PresentationCheck {
    @Override public String getCheckId() { return "PPTX_ALT_TEXT_CHECK"; }
    @Override public String getDisplayName() { return "Alt-tekst"; }

    @Override
    public List<AccessibilityFinding> check(XMLSlideShow slideShow) {
        List<AccessibilityFinding> findings = new ArrayList<>();
        List<XSLFSlide> slides = slideShow.getSlides();

        for (int i = 0; i < slides.size(); i++) {
            XSLFSlide slide = slides.get(i);
            int slideNum = i + 1;
            String slideTitle = null;

            for (XSLFShape shape : slide.getShapes()) {
                if (shape instanceof XSLFPictureShape) {
                    XSLFPictureShape pic = (XSLFPictureShape) shape;
                    String altText = pic.getAlternativeText();
                    if (altText == null || altText.trim().isEmpty()) {
                        findings.add(AccessibilityFinding.builder(getCheckId())
                                .error().wcag("1.1.1", "A")
                                .message("Afbeelding '" + pic.getShapeName()
                                        + "' op dia " + slideNum + " mist een alternatieve tekst.")
                                .suggestion("Klik met rechts op de afbeelding > "
                                        + "Alt-tekst bewerken en voeg een beschrijving toe.")
                                .location(ElementLocation.slideElement(slideNum, slideTitle,
                                        pic.getShapeName(), "Afbeelding")).build());
                    }
                } else if (shape instanceof XSLFGroupShape) {
                    // Groepen zonder alt-tekst
                    XSLFGroupShape group = (XSLFGroupShape) shape;
                    String altText = group.getAlternativeText();
                    if (altText == null || altText.trim().isEmpty()) {
                        findings.add(AccessibilityFinding.builder(getCheckId())
                                .warning().wcag("1.1.1", "A")
                                .message("Groep '" + group.getShapeName()
                                        + "' op dia " + slideNum
                                        + " mist een alternatieve tekst.")
                                .suggestion("Voeg alt-tekst toe aan de groep, of voorzie "
                                        + "individuele elementen van alt-tekst.")
                                .location(ElementLocation.slideElement(slideNum, slideTitle,
                                        group.getShapeName(), "Groep")).build());
                    }
                }
            }
        }

        return findings;
    }
}

// ============================================================================

/**
 * Checks the reading order of shapes per slide.
 */
class PptxReadingOrderCheckImpl implements PresentationCheck {
    @Override public String getCheckId() { return "PPTX_READING_ORDER_CHECK"; }
    @Override public String getDisplayName() { return "Leesvolgorde"; }

    @Override
    public List<AccessibilityFinding> check(XMLSlideShow slideShow) {
        List<AccessibilityFinding> findings = new ArrayList<>();
        List<XSLFSlide> slides = slideShow.getSlides();

        for (int i = 0; i < slides.size(); i++) {
            XSLFSlide slide = slides.get(i);
            int slideNum = i + 1;
            List<XSLFShape> shapes = slide.getShapes();

            if (shapes.size() > 1) {
                // Compare visual position (y, dan x) met XML-volgorde
                List<double[]> positions = new ArrayList<>();
                for (XSLFShape shape : shapes) {
                    java.awt.geom.Rectangle2D anchor = shape.getAnchor();
                    if (anchor != null) {
                        positions.add(new double[]{anchor.getY(), anchor.getX()});
                    }
                }

                // Detect if XML order deviates significantly van de visuele volgorde
                if (positions.size() > 2) {
                    boolean isOrdered = true;
                    for (int j = 1; j < positions.size(); j++) {
                        if (positions.get(j)[0] < positions.get(j - 1)[0] - 50) {
                            isOrdered = false;
                            break;
                        }
                    }

                    if (!isOrdered) {
                        findings.add(AccessibilityFinding.builder(getCheckId())
                                .warning().wcag("1.3.2", "A")
                                .message("De leesvolgorde op dia " + slideNum
                                        + " wijkt mogelijk af van de visuele volgorde.")
                                .suggestion("Controleer de leesvolgorde via "
                                        + "Start > Schikken > Selectievenster en pas deze aan.")
                                .location(ElementLocation.slide(slideNum, null)).build());
                    }
                }
            }
        }

        return findings;
    }
}

// ============================================================================

/**
 * Checks color contrast in text shapes against the actual slide background.
 * Uses the WCAG 2.1 relative luminance formula and contrast ratio calculation,
 * consistent with the docx ColorContrastCheck implementation.
 */
class PptxColorContrastCheckImpl implements PresentationCheck {
    @Override public String getCheckId() { return "PPTX_COLOR_CONTRAST_CHECK"; }
    @Override public String getDisplayName() { return "Kleurcontrast"; }

    @Override
    public List<AccessibilityFinding> check(XMLSlideShow slideShow) {
        List<AccessibilityFinding> findings = new ArrayList<>();
        List<XSLFSlide> slides = slideShow.getSlides();

        for (int i = 0; i < slides.size(); i++) {
            XSLFSlide slide = slides.get(i);
            int slideNum = i + 1;
            java.awt.Color bgColor = resolveSlideBackground(slide, slideShow);
            boolean flagged = false;

            for (XSLFShape shape : slide.getShapes()) {
                if (flagged) break;
                if (shape instanceof XSLFTextShape) {
                    XSLFTextShape textShape = (XSLFTextShape) shape;

                    // Determine effective background: shape fill overrides slide background
                    java.awt.Color effectiveBg = bgColor;
                    java.awt.Color shapeFill = textShape.getFillColor();
                    if (shapeFill != null) {
                        effectiveBg = shapeFill;
                    }

                    for (XSLFTextParagraph paragraph : textShape.getTextParagraphs()) {
                        for (XSLFTextRun run : paragraph.getTextRuns()) {
                            java.awt.Color fontColor = run.getFontColor();
                            if (fontColor == null) continue;

                            String fgHex = colorToHex(fontColor);
                            String bgHex = colorToHex(effectiveBg);
                            double ratio = ColorContrastCheck.calculateContrastRatio(fgHex, bgHex);

                            // Determine if text is "large" (≥18pt or ≥14pt bold)
                            double fontSize = run.getFontSize();
                            boolean isBold = run.isBold();
                            boolean isLargeText = fontSize >= 18.0
                                    || (fontSize >= 14.0 && isBold);
                            double requiredRatio = isLargeText ? 3.0 : 4.5;

                            if (ratio < requiredRatio) {
                                findings.add(AccessibilityFinding.builder(getCheckId())
                                        .warning().wcag("1.4.3", "AA")
                                        .message(String.format(
                                                "Onvoldoende kleurcontrast op dia %d in '%s': "
                                                        + "tekst #%s op achtergrond #%s "
                                                        + "(ratio %.1f:1, vereist %.1f:1 voor %s tekst).",
                                                slideNum, shape.getShapeName(),
                                                fgHex, bgHex, ratio, requiredRatio,
                                                isLargeText ? "grote" : "normale"))
                                        .suggestion("Gebruik een tekstkleur met minimaal "
                                                + requiredRatio + ":1 contrast ten opzichte "
                                                + "van de achtergrond.")
                                        .location(ElementLocation.slideElement(slideNum, null,
                                                shape.getShapeName(), "Tekstvak")).build());
                                flagged = true;
                                break;
                            }
                        }
                        if (flagged) break;
                    }
                }
            }
        }

        return findings;
    }

    /**
     * Resolves the effective background color for a slide by checking
     * (in order): slide background fill, slide layout background, slide master background.
     * Falls back to white if no background is explicitly set.
     */
    private java.awt.Color resolveSlideBackground(XSLFSlide slide, XMLSlideShow slideShow) {
        // 1. Check slide's own background
        XSLFBackground slideBg = slide.getBackground();
        if (slideBg != null) {
            java.awt.Color color = slideBg.getFillColor();
            if (color != null) return color;
        }

        // 2. Check slide layout background
        XSLFSlideLayout layout = slide.getSlideLayout();
        if (layout != null) {
            XSLFBackground layoutBg = layout.getBackground();
            if (layoutBg != null) {
                java.awt.Color color = layoutBg.getFillColor();
                if (color != null) return color;
            }

            // 3. Check slide master background
            XSLFSlideMaster master = layout.getSlideMaster();
            if (master != null) {
                XSLFBackground masterBg = master.getBackground();
                if (masterBg != null) {
                    java.awt.Color color = masterBg.getFillColor();
                    if (color != null) return color;
                }
            }
        }

        // Default: assume white background
        return java.awt.Color.WHITE;
    }

    private String colorToHex(java.awt.Color color) {
        return String.format("%02X%02X%02X", color.getRed(), color.getGreen(), color.getBlue());
    }
}

// ============================================================================

/**
 * Checks tables in presentations.
 */
class PptxTableCheckImpl implements PresentationCheck {
    @Override public String getCheckId() { return "PPTX_TABLE_CHECK"; }
    @Override public String getDisplayName() { return "Tabeltoegankelijkheid"; }

    @Override
    public List<AccessibilityFinding> check(XMLSlideShow slideShow) {
        List<AccessibilityFinding> findings = new ArrayList<>();
        List<XSLFSlide> slides = slideShow.getSlides();

        for (int i = 0; i < slides.size(); i++) {
            XSLFSlide slide = slides.get(i);
            int slideNum = i + 1;

            for (XSLFShape shape : slide.getShapes()) {
                if (shape instanceof XSLFTable) {
                    XSLFTable table = (XSLFTable) shape;

                    // Check complexity
                    if (table.getNumberOfRows() > 6 || table.getNumberOfColumns() > 6) {
                        findings.add(AccessibilityFinding.builder(getCheckId())
                                .warning().wcag("1.3.1", "A")
                                .message("Complexe tabel (" + table.getNumberOfRows()
                                        + "×" + table.getNumberOfColumns()
                                        + ") op dia " + slideNum
                                        + ". Complexe tabellen zijn moeilijk "
                                        + "toegankelijk in presentaties.")
                                .suggestion("Vereenvoudig de tabel of splits deze in "
                                        + "meerdere kleinere tabellen.")
                                .location(ElementLocation.slideElement(slideNum, null,
                                        shape.getShapeName(), "Tabel")).build());
                    }

                    // Detect empty cells
                    int emptyCells = 0;
                    for (int r = 0; r < table.getNumberOfRows(); r++) {
                        for (int c = 0; c < table.getNumberOfColumns(); c++) {
                            XSLFTableCell cell = table.getCell(r, c);
                            if (cell != null && (cell.getText() == null
                                    || cell.getText().trim().isEmpty())) {
                                emptyCells++;
                            }
                        }
                    }
                    if (emptyCells > 2) {
                        findings.add(AccessibilityFinding.builder(getCheckId())
                                .info().wcag("1.3.1", "A")
                                .message("Tabel op dia " + slideNum + " bevat "
                                        + emptyCells + " lege cellen.")
                                .suggestion("Vul lege cellen met een streepje (–) "
                                        + "of 'n.v.t.' zodat schermlezers de cel niet overslaan.")
                                .location(ElementLocation.slideElement(slideNum, null,
                                        shape.getShapeName(), "Tabel")).build());
                    }
                }
            }
        }

        return findings;
    }
}

// ============================================================================

/**
 * Checks hyperlink texts in presentations.
 */
class PptxLinkTextCheckImpl implements PresentationCheck {

    private static final Set<String> VAGUE_TEXTS = Set.of(
            "klik hier", "hier", "link", "lees meer", "meer info", "meer",
            "click here", "here", "read more", "more", "more info");

    @Override public String getCheckId() { return "PPTX_LINK_TEXT_CHECK"; }
    @Override public String getDisplayName() { return "Linkteksten"; }

    @Override
    public List<AccessibilityFinding> check(XMLSlideShow slideShow) {
        List<AccessibilityFinding> findings = new ArrayList<>();
        List<XSLFSlide> slides = slideShow.getSlides();

        for (int i = 0; i < slides.size(); i++) {
            XSLFSlide slide = slides.get(i);
            int slideNum = i + 1;

            for (XSLFShape shape : slide.getShapes()) {
                if (shape instanceof XSLFTextShape) {
                    XSLFTextShape textShape = (XSLFTextShape) shape;
                    for (XSLFTextParagraph para : textShape.getTextParagraphs()) {
                        for (XSLFTextRun run : para.getTextRuns()) {
                            XSLFHyperlink link = run.getHyperlink();
                            if (link != null) {
                                String text = run.getRawText();
                                if (text == null) continue;
                                String lower = text.trim().toLowerCase();

                                if (lower.startsWith("http://") || lower.startsWith("https://")) {
                                    findings.add(AccessibilityFinding.builder(getCheckId())
                                            .warning().wcag("2.4.4", "A")
                                            .message("Hyperlink op dia " + slideNum
                                                    + " toont de URL als tekst.")
                                            .suggestion("Gebruik een beschrijvende tekst.")
                                            .location(ElementLocation.slideElement(slideNum, null,
                                                    shape.getShapeName(), "Hyperlink")).build());
                                } else if (VAGUE_TEXTS.contains(lower)) {
                                    findings.add(AccessibilityFinding.builder(getCheckId())
                                            .warning().wcag("2.4.4", "A")
                                            .message("Hyperlink '" + text + "' op dia "
                                                    + slideNum + " is niet beschrijvend.")
                                            .suggestion("Gebruik tekst die het doel beschrijft.")
                                            .location(ElementLocation.slideElement(slideNum, null,
                                                    shape.getShapeName(), "Hyperlink")).build());
                                }
                            }
                        }
                    }
                }
            }
        }

        return findings;
    }
}
