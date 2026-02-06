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
 * NiFi processor that inserts WCAG findings as annotations (Word comments)
 * into the document.
 *
 * This processor combines the check and annotation steps:
 * 1. Checks the document against WCAG criteria
 * 2. Adds findings as comments to the document
 * 3. Forwards the annotated document
 *
 * Ideal for the Word plugin use case: the document comes in,
 * gets checked, and goes back with annotations that are directly
 * visible in Word.
 */
@Tags({"wcag", "accessibility", "annotate", "comment", "docx"})
@CapabilityDescription("Controleert een .docx-document op WCAG-toegankelijkheid "
        + "en voegt de bevindingen als Word-comments (annotaties) toe aan het document.")
public class WcagAnnotateDocument extends AbstractProcessor {

    public static final Relationship REL_ANNOTATED = new Relationship.Builder()
            .name("annotated")
            .description("The annotated document with WCAG findings as comments")
            .build();

    public static final Relationship REL_REPORT = new Relationship.Builder()
            .name("report")
            .description("JSON report with all findings")
            .build();

    public static final Relationship REL_FAILURE = new Relationship.Builder()
            .name("failure")
            .description("Documents that could not be processed")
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

            // Step 1: Read document and run checks
            AccessibilityReport report = new AccessibilityReport();
            report.setSourceApplication(sourceApp);
            report.setDocumentId(documentId);
            report.setCallbackUrl(callbackUrl);

            // We need to read the document twice: for checks and for annotation
            // Store it in a buffer
            byte[] documentBytes;
            try (InputStream in = session.read(flowFile);
                 ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
                in.transferTo(baos);
                documentBytes = baos.toByteArray();
            }

            // Run checks
            try (XWPFDocument document =
                         new XWPFDocument(new ByteArrayInputStream(documentBytes))) {
                DocumentContext docCtx = new DocumentContext(document);
                for (AccessibilityCheck check : checks) {
                    report.addAllFindings(check.check(document, docCtx));
                }
            }

            report.buildSummary();

            // Step 2: Annotate the document
            FlowFile annotatedFlowFile = session.create(flowFile);
            annotatedFlowFile = session.write(annotatedFlowFile, out -> {
                try (InputStream docIn = new ByteArrayInputStream(documentBytes)) {
                    annotator.annotate(docIn, report, out);
                }
            });

            // Attributes on the annotated document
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

            // Step 3: JSON report
            FlowFile reportFlowFile = session.create(flowFile);
            reportFlowFile = session.write(reportFlowFile, out -> {
                out.write(report.toJson().getBytes("UTF-8"));
            });
            reportFlowFile = session.putAttribute(reportFlowFile,
                    "mime.type", "application/json");
            session.transfer(reportFlowFile, REL_REPORT);

            // Remove the original (replaced by annotated version)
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
