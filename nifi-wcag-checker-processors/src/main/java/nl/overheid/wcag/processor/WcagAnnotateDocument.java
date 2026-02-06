package nl.overheid.wcag.processor;

import nl.overheid.wcag.annotation.DocumentAnnotator;
import nl.overheid.wcag.check.*;
import nl.overheid.wcag.model.AccessibilityFinding;
import nl.overheid.wcag.model.AccessibilityReport;
import org.apache.nifi.annotation.documentation.CapabilityDescription;
import org.apache.nifi.annotation.documentation.Tags;
import org.apache.nifi.components.PropertyDescriptor;
import org.apache.nifi.flowfile.FlowFile;
import org.apache.nifi.processor.*;
import org.apache.nifi.processor.exception.ProcessException;
import org.apache.poi.xwpf.usermodel.XWPFDocument;

import java.io.*;
import java.util.*;

/**
 * NiFi processor die WCAG-bevindingen als annotaties (Word-comments)
 * in het document plaatst.
 *
 * Deze processor combineert de check- en annotatie-stap:
 * 1. Controleert het document op WCAG-criteria
 * 2. Voegt bevindingen als comments toe aan het document
 * 3. Stuurt het geannoteerde document door
 *
 * Ideaal voor de Word-plugin use case: het document komt binnen,
 * wordt gecontroleerd, en gaat terug met annotaties die direct
 * zichtbaar zijn in Word.
 */
@Tags({"wcag", "accessibility", "annotate", "comment", "docx"})
@CapabilityDescription("Controleert een .docx-document op WCAG-toegankelijkheid "
        + "en voegt de bevindingen als Word-comments (annotaties) toe aan het document.")
public class WcagAnnotateDocument extends AbstractProcessor {

    public static final Relationship REL_ANNOTATED = new Relationship.Builder()
            .name("annotated")
            .description("Het geannoteerde document met WCAG-bevindingen als comments")
            .build();

    public static final Relationship REL_REPORT = new Relationship.Builder()
            .name("report")
            .description("JSON-rapport met alle bevindingen")
            .build();

    public static final Relationship REL_FAILURE = new Relationship.Builder()
            .name("failure")
            .description("Documenten die niet verwerkt konden worden")
            .build();

    private List<AccessibilityCheck> checks;
    private DocumentAnnotator annotator;

    @Override
    protected void init(ProcessorInitializationContext ctx) {
        checks = List.of(
            new AltTextCheck(),
            new HeadingStructureCheck(),
            new DocumentLanguageCheck(),
            new TableHeaderCheck(),
            new ListStructureCheck(),
            new ColorContrastCheck(),
            new DocumentTitleCheck(),
            new LinkTextCheck(),
            new ReadingOrderCheck(),
            new SensoryCharacteristicsCheck(),
            new UseOfColorCheck(),
            new TextSpacingCheck(),
            new ImagesOfTextCheck(),
            new NonTextContrastCheck(),
            new TableOfContentsCheck(),
            new FormFieldCheck(),
            new ConsistentIdentificationCheck(),
            new DocumentParsingCheck()
        );
        annotator = new DocumentAnnotator();
    }

    @Override
    public Set<Relationship> getRelationships() {
        return Set.of(REL_ANNOTATED, REL_REPORT, REL_FAILURE);
    }

    @Override
    protected List<PropertyDescriptor> getSupportedPropertyDescriptors() {
        return Collections.emptyList();
    }

    @Override
    public void onTrigger(ProcessContext ctx, ProcessSession session)
            throws ProcessException {
        FlowFile flowFile = session.get();
        if (flowFile == null) return;

        try {
            String sourceApp = flowFile.getAttribute("source.application");
            String documentId = flowFile.getAttribute("source.document.id");
            String callbackUrl = flowFile.getAttribute("callback.url");

            // Stap 1: Lees document en voer checks uit
            AccessibilityReport report = new AccessibilityReport();
            report.setSourceApplication(sourceApp);
            report.setDocumentId(documentId);
            report.setCallbackUrl(callbackUrl);

            // We moeten het document twee keer lezen: voor checks en voor annotatie
            // Sla het op in een buffer
            byte[] documentBytes;
            try (InputStream in = session.read(flowFile);
                 ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
                in.transferTo(baos);
                documentBytes = baos.toByteArray();
            }

            // Voer checks uit
            try (XWPFDocument document =
                         new XWPFDocument(new ByteArrayInputStream(documentBytes))) {
                DocumentContext docCtx = new DocumentContext(document);
                for (AccessibilityCheck check : checks) {
                    report.addAllFindings(check.check(document, docCtx));
                }
            }

            report.buildSummary();

            // Stap 2: Annoteer het document
            FlowFile annotatedFlowFile = session.create(flowFile);
            annotatedFlowFile = session.write(annotatedFlowFile, out -> {
                try (InputStream docIn = new ByteArrayInputStream(documentBytes)) {
                    annotator.annotate(docIn, report, out);
                }
            });

            // Attributen op het geannoteerde document
            Map<String, String> attrs = new HashMap<>();
            attrs.put("wcag.total.findings",
                    String.valueOf(report.getSummary().getTotalFindings()));
            attrs.put("wcag.errors",
                    String.valueOf(report.getSummary().getErrors()));
            attrs.put("wcag.warnings",
                    String.valueOf(report.getSummary().getWarnings()));
            attrs.put("wcag.status", determineStatus(report));
            attrs.put("mime.type",
                    "application/vnd.openxmlformats-officedocument"
                    + ".wordprocessingml.document");
            if (sourceApp != null) attrs.put("source.application", sourceApp);
            if (documentId != null) attrs.put("source.document.id", documentId);

            annotatedFlowFile = session.putAllAttributes(annotatedFlowFile, attrs);
            session.transfer(annotatedFlowFile, REL_ANNOTATED);

            // Stap 3: JSON-rapport
            FlowFile reportFlowFile = session.create(flowFile);
            reportFlowFile = session.write(reportFlowFile, out -> {
                out.write(report.toJson().getBytes("UTF-8"));
            });
            reportFlowFile = session.putAttribute(reportFlowFile,
                    "mime.type", "application/json");
            session.transfer(reportFlowFile, REL_REPORT);

            // Verwijder het origineel (vervangen door geannoteerde versie)
            session.remove(flowFile);

        } catch (Exception e) {
            getLogger().error("Fout bij WCAG-annotatie: {}", e.getMessage(), e);
            session.transfer(flowFile, REL_FAILURE);
        }
    }

    private String determineStatus(AccessibilityReport report) {
        if (report.getSummary().getErrors() > 0) return "FAIL";
        if (report.getSummary().getWarnings() > 0) return "REVIEW";
        return "PASS";
    }
}
