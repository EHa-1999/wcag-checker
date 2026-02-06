# WCAG Accessibility Checker

[![License: EUPL-1.2](https://img.shields.io/badge/License-EUPL--1.2-blue.svg)](https://opensource.org/license/EUPL-1.2)
[![Java 17+](https://img.shields.io/badge/Java-17%2B-orange.svg)](https://openjdk.org/)
[![WCAG 2.1 AA](https://img.shields.io/badge/WCAG-2.1%20AA-green.svg)](https://www.w3.org/WAI/WCAG21/quickref/)

Automated WCAG 2.1 AA accessibility checking for `.docx`, `.xlsx`, and `.pptx` documents.
34 checks across 3 document formats, 22 WCAG criteria, with per-finding location information,
configurable metadata profiles (WCAG, MDTO Basic, MDTO Extended),
and annotation support (Word comments inserted directly into the document).

> **For Dutch government organizations** — This project helps government organizations
> comply with accessibility requirements mandated by the
> *Wet digitale overheid* (Wdo) and *Tijdelijk besluit digitale toegankelijkheid overheid*.

> **Note on language**: All user-facing text (error messages, suggestions, UI labels, dashboard)
> is in **Dutch**, as the end users are Dutch government employees.
> All developer-facing text (code comments, Javadoc, README, API docs) is in **English**.

## Architecture Overview

```
┌─────────────────────────────────────────────────────────────────────────┐
│                            USERS                                         │
│                                                                          │
│  📝 MS Word     📝 LibreOffice    📁 Windows Explorer   📁 Linux FM    │
│   (Add-in)       (Extension)       (Shell extension)     (Context menu) │
│                                                                          │
│  🌐 Web Dashboard        🔌 REST API        📦 Batch/DMS               │
│                                                                          │
└──────────────────────────────┬───────────────────────────────────────────┘
                               │
                    ┌──────────┴──────────┐
                    │                     │
              ┌─────▼─────┐       ┌───────▼──────┐
              │ Standalone │       │  Apache NiFi  │
              │  Service   │       │  (Processor)  │
              │ (v4.0)     │       │  (v2.0)       │
              └─────┬──────┘       └───────┬──────┘
                    │                      │
                    └──────────┬───────────┘
                               │
                    ┌──────────▼──────────┐
                    │  34 WCAG Checks     │
                    │  3 document formats  │
                    │  (Shared core)       │
                    └─────────────────────┘
```

## Project Structure

```
wcag-checker/
│
├── nifi-wcag-checker-processors/        # 🔧 Core: 34 WCAG checks + models
│   └── src/main/java/nl/overheid/wcag/
│       ├── check/                       #    Docx AccessibilityCheck implementations (18+1)
│       ├── check/xlsx/                  #    Xlsx SpreadsheetCheck implementations (8)
│       ├── check/pptx/                  #    Pptx PresentationCheck implementations (8)
│       ├── model/                       #    Report, Finding, Location, DocumentType, MetadataProfile
│       ├── runner/                      #    CheckRunner orchestrator (multi-format)
│       ├── annotation/                  #    DocumentAnnotator (Word comments)
│       └── processor/                   #    NiFi processors
│
├── nifi-wcag-checker-nar/               # 📦 NiFi NAR packaging
│
├── wcag-standalone-service/             # 🌐 Standalone REST API + Web Dashboard
│   └── src/main/
│       ├── java/.../standalone/         #    Spring Boot application
│       └── resources/
│           ├── templates/dashboard.html #    Web dashboard
│           └── application.properties   #    Configuration
│
├── integrations/
│   ├── word-addin/                      # 📝 Microsoft Word Add-in (Office.js)
│   ├── libreoffice-ext/                 # 📝 LibreOffice Extension (Python UNO)
│   ├── windows-explorer/                # 📁 Windows Explorer (C# .NET 8)
│   └── linux-filemanager/               # 📁 Linux FM (Nemo/Nautilus/Dolphin/Thunar)
│
├── Dockerfile                           # 🐳 Container build
├── docker-compose.yml                   # 🐳 Local deployment
├── pom.xml                              # Maven parent POM
└── LICENSE                              # EUPL-1.2
```

## Quick Start

### Option 1: Docker (recommended)

```bash
docker compose up -d
# Open http://localhost:8080 for the web dashboard
# API: POST http://localhost:8080/api/check
# Docs: http://localhost:8080/api/docs
```

### Option 2: Standalone JAR

```bash
cd wcag-standalone-service
mvn package -DskipTests
java -jar target/wcag-standalone-service-4.0.0-SNAPSHOT.jar
```

### Option 3: Apache NiFi

```bash
mvn clean package -DskipTests
cp nifi-wcag-checker-nar/target/*.nar $NIFI_HOME/lib/
# Restart NiFi
```

## API

### POST /api/check — JSON report

```bash
# Check a Word document
curl -X POST http://localhost:8080/api/check \
  -F "file=@document.docx" \
  -H "source.application: cli"

# Check an Excel file with MDTO metadata profile
curl -X POST "http://localhost:8080/api/check?metadataProfile=MDTO_BASIS" \
  -F "file=@spreadsheet.xlsx"

# Check a PowerPoint presentation
curl -X POST http://localhost:8080/api/check \
  -F "file=@presentation.pptx"
```

Response:
```json
{
  "documentId": "document.docx",
  "documentType": "DOCX",
  "metadataProfile": "WCAG",
  "summary": { "errors": 3, "warnings": 4, "infos": 1 },
  "findings": [
    {
      "checkId": "ALT_TEXT_CHECK",
      "severity": "ERROR",
      "wcagCriterion": "1.1.1",
      "message": "Afbeelding mist een alternatieve tekst.",
      "suggestion": "Voeg een beschrijvende alt-tekst toe.",
      "location": { "type": "IMAGE", "imageName": "grafiek.png" }
    }
  ]
}
```

### POST /api/check/annotate — Annotated document (.docx only)

```bash
curl -X POST http://localhost:8080/api/check/annotate \
  -F "file=@document.docx" \
  -o wcag-document.docx
```

Returns the `.docx` file with WCAG findings inserted as Word comments.

### GET /api/check/profiles — Available metadata profiles

```json
{
  "profiles": [
    { "id": "WCAG", "displayName": "WCAG 2.1 AA", "description": "Alleen titel en taal" },
    { "id": "MDTO_BASIS", "displayName": "MDTO Basis", "description": "WCAG + auteur, onderwerp, trefwoorden" },
    { "id": "MDTO_UITGEBREID", "displayName": "MDTO Uitgebreid", "description": "Alle metadata-velden" }
  ]
}
```

### GET /api/check/info — Service info per profile

### GET /api/health — Health check

## Metadata Profiles

| Profile | Fields checked | Use case |
|---|---|---|
| **WCAG** (default) | Title, language | Basic WCAG 2.1 AA compliance |
| **MDTO_BASIS** | WCAG + author, subject, keywords | Dutch government basic archiving |
| **MDTO_UITGEBREID** | All fields incl. category, dates, status | Full MDTO compliance |

## Checks Overview

### Word (.docx) — 18 checks, 22 WCAG criteria

| # | Check | WCAG | Level | Description |
|---|---|---|---|---|
| 1 | AltTextCheck | 1.1.1 | A | Alt text for images |
| 2 | HeadingStructureCheck | 1.3.1 | A | Heading hierarchy and fake headings |
| 3 | DocumentLanguageCheck | 3.1.1 | A | Document language set |
| 4 | TableHeaderCheck | 1.3.1 | A | Table headers marked |
| 5 | ListStructureCheck | 1.3.1 | A | Semantic lists |
| 6 | ColorContrastCheck | 1.4.3 | AA | Text/background contrast |
| 7 | DocumentTitleCheck | 2.4.2 | A | Document title in properties |
| 8 | LinkTextCheck | 2.4.4 | A | Descriptive link texts |
| 9 | ReadingOrderCheck | 1.3.2 | A | Reading order |
| 10 | SensoryCharacteristicsCheck | 1.3.3 | A | References to color/shape |
| 11 | UseOfColorCheck | 1.4.1 | A | Color as sole information |
| 12 | TextSpacingCheck | 1.4.4/1.4.12 | AA | Font size, line spacing |
| 13 | ImagesOfTextCheck | 1.4.5 | AA | Screenshots/scans |
| 14 | NonTextContrastCheck | 1.4.11 | AA | Table border contrast |
| 15 | TableOfContentsCheck | 2.4.1/2.4.5 | A/AA | Table of contents |
| 16 | FormFieldCheck | 3.3.1/3.3.2/4.1.2 | A | Form field labels |
| 17 | ConsistentIdentificationCheck | 3.2.4 | AA | Font proliferation |
| 18 | DocumentParsingCheck | 4.1.1 | A | Empty paragraphs, nested tables |

### Excel (.xlsx) — 8 checks

| Check | WCAG | Description |
|---|---|---|
| Title / Language | 2.4.2 / 3.1.1 | Document title and language |
| SheetNameCheck | 2.4.2 | Default sheet names detected |
| TableStructureCheck | 1.3.1 | Merged cells, missing formal tables |
| AltTextCheck | 1.1.1 | Images and charts without alt text |
| ColorContrastCheck | 1.4.3 | Colored backgrounds flagged |
| TextSpacingCheck | 1.4.4 / 3.2.4 | Small fonts, font proliferation |
| LinkTextCheck | 2.4.4 | Vague or URL-only link texts |

### PowerPoint (.pptx) — 8 checks

| Check | WCAG | Description |
|---|---|---|
| Title / Language | 2.4.2 / 3.1.1 | Presentation title and language |
| SlideTitleCheck | 2.4.2 | Missing or duplicate slide titles |
| AltTextCheck | 1.1.1 | Images and groups without alt text |
| ReadingOrderCheck | 1.3.2 | Visual vs. XML reading order |
| ColorContrastCheck | 1.4.3 | Low-contrast text detected |
| TableCheck | 1.3.1 | Complex tables, empty cells |
| LinkTextCheck | 2.4.4 | Vague or URL-only link texts |

## Integrations

| Integration | Technology | Docs |
|---|---|---|
| **MS Word Add-in** | Office.js (TypeScript) | [integrations/word-addin/](integrations/word-addin/README.md) |
| **LibreOffice Extension** | Python UNO API | [integrations/libreoffice-ext/](integrations/libreoffice-ext/README.md) |
| **Windows Explorer** | C# .NET 8 + SharpShell | [integrations/windows-explorer/](integrations/windows-explorer/README.md) |
| **Linux File Managers** | Bash + Python (Nemo/Nautilus/Dolphin/Thunar) | [integrations/linux-filemanager/](integrations/linux-filemanager/README.md) |

All integrations communicate via the same HTTP pattern: `multipart/form-data` upload, JSON report response, with an optional annotated document return for `.docx`.

## Deployment Options

| Method | Complexity | Use case |
|---|---|---|
| **Docker** | Low | Quick evaluation, small teams |
| **Standalone JAR** | Low | Servers without Docker |
| **Apache NiFi** | Medium | Existing NiFi infrastructure, complex flows |
| **Kubernetes** | High | Scalable production environments |

## Development

### Prerequisites

- Java 17+
- Maven 3.8+
- Docker (optional)

### Building

```bash
# Full build
mvn clean package -DskipTests

# Run standalone service
cd wcag-standalone-service
mvn spring-boot:run
```

### Key Design Decisions

- **Hub-and-spoke architecture**: Apache NiFi and standalone REST service act as processing hubs; multiple client integrations (Office plugins, file manager extensions, web dashboard) provide different access patterns.
- **Format-agnostic report model**: `AccessibilityReport`, `AccessibilityFinding`, and `ElementLocation` work across all document types. `ElementLocation` has format-specific subtypes (SHEET, SLIDE, SPREADSHEET_CELL, etc.).
- **CheckRunner orchestrator**: Centralizes check selection based on document type and metadata profile. Backward compatible — at the default WCAG profile, the original standalone `DocumentTitleCheck` and `DocumentLanguageCheck` are used.
- **User-facing strings stay Dutch**: All `.message()` and `.suggestion()` content is in Dutch for government end users. Developer comments and Javadoc are in English.
- **No external dependencies in client integrations**: The LibreOffice extension uses only Python stdlib; the Explorer extension uses only .NET built-ins. This ensures compatibility with secure government workstations.

## Roadmap

### v2.0 — NiFi Core ✅
- [x] 18 WCAG checks with location information
- [x] JSON reporting + Word annotations
- [x] HTTP API via NiFi ListenHTTP

### v3.0 — Office & OS Integrations ✅
- [x] Microsoft Word Add-in (Office.js)
- [x] LibreOffice Writer extension (Python UNO)
- [x] Windows Explorer shell extension (C# .NET 8)
- [x] Linux file managers (Nemo/Nautilus/Dolphin/Thunar)

### v4.0 — Platform (current) ✅
- [x] Standalone REST API (Spring Boot, no NiFi dependency)
- [x] Web dashboard with drag-and-drop upload
- [x] Docker container + docker-compose
- [x] OpenAPI documentation (Swagger UI)
- [x] Monorepo — all components in one repository
- [x] Multi-format support (.xlsx and .pptx alongside .docx)
- [x] Configurable metadata profile (WCAG, MDTO Basic, MDTO Extended)

### v5.0 — DMS Integration (planned)
- [ ] ZGW Documenten API (DRC) integration
- [ ] Notification-driven reactive checking
- [ ] API gateway proactive pattern for bulk checking
- [ ] Accessible document template library

## License

Copyright © 2025, contributors to the WCAG Accessibility Checker project.

Licensed under the [European Union Public Licence v1.2 (EUPL-1.2)](LICENSE).

The EUPL was specifically designed for software by European government organizations and is
compatible with GPL v2/v3, AGPL v3, MPL v2, LGPL, and other widely used open source licenses.
