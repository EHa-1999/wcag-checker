package nl.overheid.wcag.standalone;

import nl.overheid.wcag.annotation.DocumentAnnotator;
import nl.overheid.wcag.model.*;
import nl.overheid.wcag.runner.CheckRunner;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.*;
import java.util.*;

@RestController
@RequestMapping("/api")
@Tag(name = "WCAG Check", description = "WCAG 2.1 AA documentcontrole API")
public class WcagCheckController {

    private static final Logger LOG = LoggerFactory.getLogger(WcagCheckController.class);

    @PostMapping(value = "/check", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Controleer document",
        description = "Stuurt een .docx, .xlsx of .pptx bestand en ontvangt een JSON-rapport.")
    public ResponseEntity<?> checkDocument(
            @RequestPart("file") MultipartFile file,
            @RequestParam(value = "metadataProfile", required = false, defaultValue = "WCAG") String metadataProfileParam,
            @RequestHeader(value = "source.document.id", required = false) String documentId,
            @RequestHeader(value = "source.application", required = false, defaultValue = "api") String sourceApplication) {

        String filename = file.getOriginalFilename();
        if (!DocumentType.isSupported(filename)) {
            return ResponseEntity.badRequest().body(Map.of(
                    "error", "Niet-ondersteund bestandstype",
                    "message", "Ondersteunde formaten: .docx, .xlsx, .pptx",
                    "filename", filename != null ? filename : "(onbekend)"));
        }

        MetadataProfile profile = MetadataProfile.fromString(metadataProfileParam);
        LOG.info("WCAG-controle voor '{}' (bron: {}, profiel: {}, {} bytes)",
                filename, sourceApplication, profile, file.getSize());

        try {
            CheckRunner runner = new CheckRunner(profile);
            AccessibilityReport report = runner.check(file.getInputStream(), filename);
            report.setDocumentId(documentId != null ? documentId : filename);
            report.setSourceApplication(sourceApplication);

            HttpHeaders headers = new HttpHeaders();
            headers.set("X-Wcag-Status", determineStatus(report));
            headers.set("X-Wcag-Errors", String.valueOf(report.getSummary().getErrors()));
            headers.set("X-Wcag-Warnings", String.valueOf(report.getSummary().getWarnings()));
            headers.set("X-Metadata-Profile", profile.name());

            return ResponseEntity.ok().headers(headers).body(report);
        } catch (Exception e) {
            LOG.error("Fout bij WCAG-controle van '{}': {}", filename, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of(
                    "error", "Fout bij documentcontrole", "message", e.getMessage()));
        }
    }

    @PostMapping(value = "/check/annotate", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Controleer en annoteer document",
        description = "Stuurt een .docx bestand en ontvangt het terug met WCAG-comments.")
    public ResponseEntity<?> checkAndAnnotate(
            @RequestPart("file") MultipartFile file,
            @RequestParam(value = "metadataProfile", required = false, defaultValue = "WCAG") String metadataProfileParam,
            @RequestHeader(value = "source.document.id", required = false) String documentId,
            @RequestHeader(value = "source.application", required = false, defaultValue = "api") String sourceApplication) {

        String filename = file.getOriginalFilename();
        if (filename == null || !filename.toLowerCase().endsWith(".docx")) {
            return ResponseEntity.badRequest().body(Map.of(
                    "error", "Annotatie niet beschikbaar",
                    "message", "Documentannotatie is alleen beschikbaar voor .docx bestanden."));
        }

        MetadataProfile profile = MetadataProfile.fromString(metadataProfileParam);
        LOG.info("WCAG-controle + annotatie voor '{}' (profiel: {})", filename, profile);

        try {
            byte[] fileBytes = file.getBytes();

            CheckRunner runner = new CheckRunner(profile);
            AccessibilityReport report;
            try (InputStream is = new ByteArrayInputStream(fileBytes)) {
                report = runner.check(is, filename);
            }
            report.setDocumentId(documentId != null ? documentId : filename);
            report.setSourceApplication(sourceApplication);

            byte[] annotatedDoc;
            try (InputStream is = new ByteArrayInputStream(fileBytes);
                 ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                DocumentAnnotator annotator = new DocumentAnnotator();
                annotator.annotate(is, report, out);
                annotatedDoc = out.toByteArray();
            }

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.parseMediaType(
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document"));
            headers.set("X-Wcag-Status", determineStatus(report));
            headers.set("X-Wcag-Report", Base64.getEncoder().encodeToString(report.toJson().getBytes()));
            headers.set("X-Metadata-Profile", profile.name());
            headers.setContentDisposition(ContentDisposition.builder("attachment")
                    .filename("wcag-" + filename).build());

            return ResponseEntity.ok().headers(headers).body(annotatedDoc);
        } catch (Exception e) {
            LOG.error("Fout bij annoteren van '{}': {}", filename, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of(
                    "error", "Fout bij documentannotatie", "message", e.getMessage()));
        }
    }

    @GetMapping("/check/profiles")
    @Operation(summary = "Beschikbare metadataprofielen")
    public ResponseEntity<?> getProfiles() {
        List<Map<String, String>> profiles = new ArrayList<>();
        for (MetadataProfile p : MetadataProfile.values()) {
            profiles.add(Map.of("id", p.name(), "displayName", p.getDisplayName(), "description", p.getDescription()));
        }
        return ResponseEntity.ok(Map.of("profiles", profiles));
    }

    @GetMapping("/check/info")
    @Operation(summary = "Service-informatie")
    public ResponseEntity<?> getInfo(
            @RequestParam(value = "metadataProfile", required = false, defaultValue = "WCAG") String metadataProfileParam) {
        MetadataProfile profile = MetadataProfile.fromString(metadataProfileParam);
        CheckRunner runner = new CheckRunner(profile);

        Map<String, Object> info = new LinkedHashMap<>();
        info.put("service", "WCAG Toegankelijkheidscontrole");
        info.put("version", "4.0.0");
        info.put("metadataProfile", profile.name());

        Map<String, Object> formats = new LinkedHashMap<>();
        for (DocumentType dt : DocumentType.values()) {
            formats.put(dt.getExtension(), Map.of("checkCount", runner.getCheckCount(dt), "checks", runner.getCheckNames(dt)));
        }
        info.put("formats", formats);
        info.put("totalChecks", runner.getTotalCheckCount());
        return ResponseEntity.ok(info);
    }

    @GetMapping("/health")
    @Operation(summary = "Service status")
    public Map<String, Object> health() {
        return Map.of(
                "status", "UP",
                "service", "WCAG Toegankelijkheidscontrole",
                "version", "4.0.0",
                "supportedFormats", List.of("docx", "xlsx", "pptx"),
                "metadataProfiles", List.of("WCAG", "MDTO_BASIS", "MDTO_UITGEBREID"),
                "wcagLevel", "AA",
                "wcagVersion", "2.1");
    }

    private String determineStatus(AccessibilityReport report) {
        if (report.getSummary().getErrors() > 0) return "FAIL";
        if (report.getSummary().getWarnings() > 0) return "REVIEW";
        return "PASS";
    }
}
