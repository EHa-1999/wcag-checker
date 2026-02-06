# WCAG Toegankelijkheidscontrole

[![License: EUPL-1.2](https://img.shields.io/badge/License-EUPL--1.2-blue.svg)](https://opensource.org/license/EUPL-1.2)
[![Java 17+](https://img.shields.io/badge/Java-17%2B-orange.svg)](https://openjdk.org/)
[![WCAG 2.1 AA](https://img.shields.io/badge/WCAG-2.1%20AA-green.svg)](https://www.w3.org/WAI/WCAG21/quickref/)

Geautomatiseerde controle van `.docx`, `.xlsx` en `.pptx` documenten op **WCAG 2.1 AA** toegankelijkheid.
34 checks over 3 documentformaten, 22 WCAG-criteria, met locatie-informatie per bevinding,
configureerbaar metadataprofiel (WCAG, MDTO Basis, MDTO Uitgebreid),
en annotatie-ondersteuning (Word-comments direct in het document).

> **Voor de Nederlandse overheid** — Dit project ondersteunt overheidsorganisaties
> bij het voldoen aan de toegankelijkheidseisen zoals vereist door de
> Wet digitale overheid (Wdo) en het Tijdelijk besluit digitale toegankelijkheid overheid.

## Overzicht

```
┌─────────────────────────────────────────────────────────────────────────┐
│                          GEBRUIKERS                                      │
│                                                                          │
│  📝 MS Word     📝 LibreOffice    📁 Windows Verkenner   📁 Linux FM   │
│   (Add-in)       (Extensie)        (Shell extension)      (Context menu)│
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
                    │  18 WCAG Checks     │
                    │  22 WCAG-criteria   │
                    │  (Gedeelde kern)    │
                    └─────────────────────┘
```

## Projectstructuur

```
wcag-checker/
│
├── nifi-wcag-checker-processors/        # 🔧 Kern: 34 WCAG checks + model
│   └── src/main/java/nl/overheid/wcag/
│       ├── check/                       #    Docx AccessibilityCheck implementaties (18+1)
│       ├── check/xlsx/                  #    Xlsx SpreadsheetCheck implementaties (8)
│       ├── check/pptx/                  #    Pptx PresentationCheck implementaties (8)
│       ├── model/                       #    Report, Finding, Location, DocumentType, MetadataProfile
│       ├── runner/                      #    CheckRunner orchestrator (multi-format)
│       ├── annotation/                  #    DocumentAnnotator (Word-comments)
│       └── processor/                   #    NiFi processors
│
├── nifi-wcag-checker-nar/               # 📦 NiFi NAR packaging
│
├── wcag-standalone-service/             # 🌐 Standalone REST API + Web Dashboard
│   └── src/main/
│       ├── java/.../standalone/         #    Spring Boot applicatie
│       └── resources/
│           ├── templates/dashboard.html #    Web dashboard
│           └── application.properties   #    Configuratie
│
├── integrations/
│   ├── word-addin/                      # 📝 Microsoft Word Add-in (Office.js)
│   ├── libreoffice-ext/                 # 📝 LibreOffice Extensie (Python UNO)
│   ├── windows-explorer/                # 📁 Windows Verkenner (C# .NET 8)
│   └── linux-filemanager/               # 📁 Linux FM (Nemo/Nautilus/Dolphin/Thunar)
│
├── Dockerfile                           # 🐳 Container build
├── docker-compose.yml                   # 🐳 Lokale deployment
├── pom.xml                              # Maven parent POM
└── LICENSE                              # EUPL-1.2
```

## Snel starten

### Optie 1: Docker (aanbevolen)

```bash
docker compose up -d
# Open http://localhost:8080 voor het web dashboard
# API: POST http://localhost:8080/api/check
# Docs: http://localhost:8080/api/docs
```

### Optie 2: Standalone JAR

```bash
cd wcag-standalone-service
mvn package -DskipTests
java -jar target/wcag-standalone-service-4.0.0-SNAPSHOT.jar
```

### Optie 3: Apache NiFi

```bash
mvn clean package -DskipTests
cp nifi-wcag-checker-nar/target/*.nar $NIFI_HOME/lib/
# Herstart NiFi
```

## API

### POST /api/check — JSON-rapport

```bash
curl -X POST http://localhost:8080/api/check \
  -F "file=@document.docx" \
  -H "source.application: cli"

# Met MDTO metadataprofiel:
curl -X POST "http://localhost:8080/api/check?metadataProfile=MDTO_BASIS" \
  -F "file=@spreadsheet.xlsx"
```

Response:
```json
{
  "documentId": "document.docx",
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

### POST /api/check/annotate — Geannoteerd document

```bash
curl -X POST http://localhost:8080/api/check/annotate \
  -F "file=@document.docx" \
  -o wcag-document.docx
```

Retourneert het .docx bestand met WCAG-bevindingen als Word-comments.

## 18 Checks — 22 WCAG-criteria

| # | Check | WCAG | Niveau | Beschrijving |
|---|---|---|---|---|
| 1 | AltTextCheck | 1.1.1 | A | Alt-tekst voor afbeeldingen |
| 2 | HeadingStructureCheck | 1.3.1 | A | Heading-hiërarchie en nep-headings |
| 3 | DocumentLanguageCheck | 3.1.1 | A | Documenttaal ingesteld |
| 4 | TableHeaderCheck | 1.3.1 | A | Tabelkoppen gemarkeerd |
| 5 | ListStructureCheck | 1.3.1 | A | Semantische lijsten |
| 6 | ColorContrastCheck | 1.4.3 | AA | Tekst/achtergrond contrast |
| 7 | DocumentTitleCheck | 2.4.2 | A | Documenttitel in properties |
| 8 | LinkTextCheck | 2.4.4 | A | Beschrijvende linkteksten |
| 9 | ReadingOrderCheck | 1.3.2 | A | Leesvolgorde |
| 10 | SensoryCharacteristicsCheck | 1.3.3 | A | Verwijzingen naar kleur/vorm |
| 11 | UseOfColorCheck | 1.4.1 | A | Kleur als enige informatie |
| 12 | TextSpacingCheck | 1.4.4/1.4.12 | AA | Fontgrootte, regelafstand |
| 13 | ImagesOfTextCheck | 1.4.5 | AA | Screenshots/scans |
| 14 | NonTextContrastCheck | 1.4.11 | AA | Tabelranden contrast |
| 15 | TableOfContentsCheck | 2.4.1/2.4.5 | A/AA | Inhoudsopgave |
| 16 | FormFieldCheck | 3.3.1/3.3.2/4.1.2 | A | Formulierveld labels |
| 17 | ConsistentIdentificationCheck | 3.2.4 | AA | Font-wildgroei |
| 18 | DocumentParsingCheck | 4.1.1 | A | Lege alinea's, geneste tabellen |

## Integraties

| Integratie | Technologie | Documentatie |
|---|---|---|
| **MS Word Add-in** | Office.js (TypeScript) | [integrations/word-addin/](integrations/word-addin/README.md) |
| **LibreOffice Extensie** | Python UNO API | [integrations/libreoffice-ext/](integrations/libreoffice-ext/README.md) |
| **Windows Verkenner** | C# .NET 8 + SharpShell | [integrations/windows-explorer/](integrations/windows-explorer/README.md) |
| **Linux Bestandsbeheerders** | Bash + Python (Nemo/Nautilus/Dolphin/Thunar) | [integrations/linux-filemanager/](integrations/linux-filemanager/README.md) |

## Deployment opties

| Methode | Complexiteit | Use case |
|---|---|---|
| **Docker** | Laag | Snelle evaluatie, kleine teams |
| **Standalone JAR** | Laag | Servers zonder Docker |
| **Apache NiFi** | Middel | Bestaande NiFi-infrastructuur, complexe flows |
| **Kubernetes** | Hoog | Schaalbare productieomgevingen |

## Roadmap

### v2.0 — NiFi Core ✅
- [x] 18 WCAG checks met locatie-informatie
- [x] JSON-rapportage + Word-annotaties
- [x] HTTP API via NiFi ListenHTTP

### v3.0 — Office & OS Integraties ✅
- [x] Microsoft Word Add-in (Office.js)
- [x] LibreOffice Writer extensie (Python UNO)
- [x] Windows Verkenner shell extension (C# .NET 8)
- [x] Linux bestandsbeheerders (Nemo/Nautilus/Dolphin/Thunar)

### v4.0 — Platform (huidige versie)
- [x] **Standalone REST API** (Spring Boot, los van NiFi)
- [x] **Web dashboard** met drag-and-drop upload en rapportweergave
- [x] **Docker** container + docker-compose
- [x] **OpenAPI** documentatie (Swagger UI)
- [x] **Monorepo** — alle componenten in één repository
- [x] **Ondersteuning voor `.xlsx` en `.pptx`** naast `.docx` (34 checks totaal)
- [x] **Configureerbaar metadataprofiel** (WCAG, MDTO Basis, MDTO Uitgebreid)
- [ ] Integratie met DMS-systemen (ZGW Documenten API / DRC)
- [ ] Template-bibliotheek met toegankelijke documentsjablonen

## Licentie

Copyright © 2025, bijdragers aan het WCAG Accessibility Checker project.

Gelicenseerd onder de [European Union Public Licence v1.2 (EUPL-1.2)](LICENSE).

De EUPL is specifiek ontwikkeld voor software van Europese overheden en is
compatibel met GPL v2/v3, AGPL v3, MPL v2, LGPL en andere veelgebruikte
open source licenties.
