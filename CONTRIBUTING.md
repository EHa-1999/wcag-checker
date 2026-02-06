# Contributing to WCAG Accessibility Checker

## Language Policy

| What | Language | Why |
|---|---|---|
| Code comments & Javadoc | **English** | Developer audience is international |
| README, CONTRIBUTING, docs | **English** | Developer audience |
| User-facing strings (`.message()`, `.suggestion()`, UI labels) | **Dutch** | End users are Dutch government employees |
| Git commit messages | **English** | Standard practice |
| Issue tracker | **English** | Developer collaboration |

## Architecture

```
CheckRunner (orchestrator)
├── docx checks → AccessibilityCheck interface → XWPFDocument (Apache POI)
├── xlsx checks → SpreadsheetCheck interface  → XSSFWorkbook (Apache POI)
└── pptx checks → PresentationCheck interface → XMLSlideShow (Apache POI)
         │
         ▼
    AccessibilityReport
    ├── AccessibilityFinding (with severity, WCAG criterion, Dutch message)
    └── ElementLocation (with format-specific location types)
```

### Adding a New Check

1. **Docx**: Implement `AccessibilityCheck` in `nl.overheid.wcag.check`
2. **Xlsx**: Implement `SpreadsheetCheck` in `nl.overheid.wcag.check.xlsx`, add to `XlsxCheckFactory`
3. **Pptx**: Implement `PresentationCheck` in `nl.overheid.wcag.check.pptx`, add to `PptxCheckFactory`
4. Register in `CheckRunner.buildXxxChecks()`
5. User-facing strings (message, suggestion) must be in **Dutch**

Example:
```java
public class MyNewCheck implements SpreadsheetCheck {

    @Override
    public String getCheckId() { return "MY_NEW_CHECK"; }

    @Override
    public String getDisplayName() { return "Mijn nieuwe check"; }  // Dutch

    @Override
    public List<AccessibilityFinding> check(XSSFWorkbook workbook) {
        // English comments explaining the logic
        List<AccessibilityFinding> findings = new ArrayList<>();

        // ... check logic ...

        findings.add(AccessibilityFinding.builder(getCheckId())
                .warning()
                .wcag("1.3.1", "A")
                .message("Dutch message for end users.")        // Dutch
                .suggestion("Dutch suggestion for end users.")  // Dutch
                .location(ElementLocation.sheet(0, "Sheet1"))
                .build());

        return findings;
    }
}
```

### Metadata Profiles

The `MetadataProfile` enum controls which metadata fields are checked:
- `WCAG` — title + language only (default)
- `MDTO_BASIS` — WCAG + author, subject, keywords
- `MDTO_UITGEBREID` — all fields

When adding metadata checks, respect the profile by checking `getFieldsForProfile()`.

## Building

```bash
# Full build
mvn clean package -DskipTests

# Run standalone service locally
cd wcag-standalone-service
mvn spring-boot:run
# → http://localhost:8080

# Build Docker image
docker compose build
docker compose up -d
```

## Project Layout

| Module | Purpose |
|---|---|
| `nifi-wcag-checker-processors` | Core library: checks, models, runner, annotator, NiFi processors |
| `nifi-wcag-checker-nar` | NiFi NAR packaging (wraps processors into a .nar archive) |
| `wcag-standalone-service` | Spring Boot REST API + web dashboard |
| `integrations/word-addin` | Office.js Word Add-in (TypeScript) |
| `integrations/libreoffice-ext` | LibreOffice extension (Python UNO) |
| `integrations/windows-explorer` | Windows Explorer shell extension (C# .NET 8) |
| `integrations/linux-filemanager` | Linux file manager scripts (Bash/Python) |

## Code Style

- Java 17+ features (records, sealed classes, pattern matching) are welcome
- Use the builder pattern for `AccessibilityFinding`
- Use `ElementLocation` factory methods (not constructors)
- Keep checks stateless — all state lives in the document/workbook/slideshow passed in
