package nl.overheid.wcag.processor;

import nl.overheid.wcag.model.*;
import nl.overheid.wcag.runner.CheckRunner;

import org.apache.nifi.annotation.documentation.CapabilityDescription;
import org.apache.nifi.annotation.documentation.Tags;
import org.apache.nifi.annotation.lifecycle.OnScheduled;
import org.apache.nifi.components.AllowableValue;
import org.apache.nifi.components.PropertyDescriptor;
import org.apache.nifi.flowfile.FlowFile;
import org.apache.nifi.processor.*;
import org.apache.nifi.processor.exception.ProcessException;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;

@Tags({"wcag", "accessibility", "toegankelijkheid", "docx", "xlsx", "pptx", "word", "check", "overheid"})
@CapabilityDescription("Controleert Office-documenten (.docx, .xlsx, .pptx) op WCAG 2.1 AA "
        + "toegankelijkheid. Produceert een JSON-rapport met locatie-informatie per bevinding. "
        + "Het metadataprofiel bepaalt welke metadata-velden worden gecontroleerd.")
public class WcagAccessibilityCheck extends AbstractProcessor {

    // === Property descriptors ===

    public static final AllowableValue PROFILE_WCAG = new AllowableValue(
            "WCAG", "WCAG 2.1 AA", "Alleen titel en taal");
    public static final AllowableValue PROFILE_MDTO_BASIS = new AllowableValue(
            "MDTO_BASIS", "MDTO Basis", "WCAG + auteur, onderwerp, trefwoorden");
    public static final AllowableValue PROFILE_MDTO_UITGEBREID = new AllowableValue(
            "MDTO_UITGEBREID", "MDTO Uitgebreid", "Alle metadata-velden");

    public static final PropertyDescriptor METADATA_PROFILE = new PropertyDescriptor.Builder()
            .name("metadata-profile")
            .displayName("Metadataprofiel")
            .description("Bepaalt welke metadata-velden worden gecontroleerd.")
            .allowableValues(PROFILE_WCAG, PROFILE_MDTO_BASIS, PROFILE_MDTO_UITGEBREID)
            .defaultValue(PROFILE_WCAG.getValue())
            .required(true)
            .build();

    // === Relationships ===

    public static final Relationship REL_REPORT = new Relationship.Builder()
            .name("report")
            .description("JSON-rapport met alle bevindingen")
            .build();

    public static final Relationship REL_ORIGINAL = new Relationship.Builder()
            .name("original")
            .description("Het originele document (ongewijzigd doorgestuurd)")
            .build();

    public static final Relationship REL_FAILURE = new Relationship.Builder()
            .name("failure")
            .description("Documenten die niet gecontroleerd konden worden")
            .build();

    public static final Relationship REL_UNSUPPORTED = new Relationship.Builder()
            .name("unsupported")
            .description("Bestanden met een niet-ondersteund formaat")
            .build();

    private volatile CheckRunner checkRunner;

    @Override
    protected void init(ProcessorInitializationContext ctx) {
        // CheckRunner wordt aangemaakt in onScheduled
    }

    @Override
    public Set<Relationship> getRelationships() {
        return Set.of(REL_REPORT, REL_ORIGINAL, REL_FAILURE, REL_UNSUPPORTED);
    }

    @Override
    protected List<PropertyDescriptor> getSupportedPropertyDescriptors() {
        return List.of(METADATA_PROFILE);
    }

    @OnScheduled
    public void onScheduled(ProcessContext context) {
        String profileValue = context.getProperty(METADATA_PROFILE).getValue();
        MetadataProfile profile = MetadataProfile.fromString(profileValue);
        checkRunner = new CheckRunner(profile);
        getLogger().info("WcagAccessibilityCheck geconfigureerd: {}", checkRunner.getConfigSummary());
    }

    @Override
    public void onTrigger(ProcessContext ctx, ProcessSession session) throws ProcessException {
        FlowFile flowFile = session.get();
        if (flowFile == null) return;

        String filename = flowFile.getAttribute("filename");
        if (filename == null) filename = "onbekend.docx";

        // Check of bestandstype ondersteund is
        if (!DocumentType.isSupported(filename)) {
            getLogger().warn("Niet-ondersteund bestandstype: {}", filename);
            flowFile = session.putAttribute(flowFile, "wcag.status", "UNSUPPORTED");
            session.transfer(flowFile, REL_UNSUPPORTED);
            return;
        }

        try {
            String sourceApp = flowFile.getAttribute("source.application");
            String documentId = flowFile.getAttribute("source.document.id");
            String callbackUrl = flowFile.getAttribute("callback.url");
            String profileName = ctx.getProperty(METADATA_PROFILE).getValue();

            final String fn = filename;
            final AccessibilityReport[] holder = new AccessibilityReport[1];

            session.read(flowFile, (InputStream in) -> {
                try {
                    holder[0] = checkRunner.check(in, fn);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });

            AccessibilityReport report = holder[0];
            report.setSourceApplication(sourceApp);
            report.setDocumentId(documentId);
            report.setCallbackUrl(callbackUrl);

            // Schrijf JSON-rapport als nieuw FlowFile
            FlowFile reportFlowFile = session.create(flowFile);
            reportFlowFile = session.write(reportFlowFile, out ->
                    out.write(report.toJson().getBytes(StandardCharsets.UTF_8)));

            // Zet attributen
            Map<String, String> attrs = new HashMap<>();
            attrs.put("wcag.total.findings", String.valueOf(report.getSummary().getTotalFindings()));
            attrs.put("wcag.errors", String.valueOf(report.getSummary().getErrors()));
            attrs.put("wcag.warnings", String.valueOf(report.getSummary().getWarnings()));
            attrs.put("wcag.status", report.getSummary().getErrors() > 0 ? "FAIL"
                    : report.getSummary().getWarnings() > 0 ? "REVIEW" : "PASS");
            attrs.put("wcag.document.type", report.getDocumentType() != null
                    ? report.getDocumentType().name() : "UNKNOWN");
            attrs.put("wcag.metadata.profile", profileName);
            attrs.put("mime.type", "application/json");
            if (sourceApp != null) attrs.put("source.application", sourceApp);
            if (documentId != null) attrs.put("source.document.id", documentId);
            if (callbackUrl != null) attrs.put("callback.url", callbackUrl);

            reportFlowFile = session.putAllAttributes(reportFlowFile, attrs);
            session.transfer(reportFlowFile, REL_REPORT);
            session.transfer(flowFile, REL_ORIGINAL);

        } catch (Exception e) {
            getLogger().error("Fout bij WCAG-controle van '{}': {}", filename, e.getMessage(), e);
            session.transfer(flowFile, REL_FAILURE);
        }
    }
}
