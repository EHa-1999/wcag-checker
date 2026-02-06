# WCAG Toegankelijkheidscontrole — Word Add-in

[![License: EUPL-1.2](https://img.shields.io/badge/License-EUPL--1.2-blue.svg)](https://opensource.org/license/EUPL-1.2)
[![Office.js](https://img.shields.io/badge/Office.js-Word%20API-blue.svg)](https://learn.microsoft.com/en-us/office/dev/add-ins/)

Microsoft Word Add-in (Office.js) die documenten controleert op WCAG 2.1 AA
toegankelijkheid via de [NiFi WCAG Checker](../nifi-wcag-checker/) backend-service.

> **Voor de Nederlandse overheid** — Deze plugin is onderdeel van het
> WCAG-toegankelijkheidsproject voor overheidsorganisaties, conform de
> Wet digitale overheid (Wdo).

## Architectuuroverzicht

```
┌──────────────────────────────────────────────────────────────┐
│                     MICROSOFT WORD                            │
│                                                               │
│  ┌─────────────────────────┐  ┌────────────────────────────┐ │
│  │       DOCUMENT          │  │     TASKPANE (Add-in)      │ │
│  │                         │  │                            │ │
│  │  ┌───────────────────┐  │  │  ┌──────────────────────┐  │ │
│  │  │ Paragraaf 1       │◄─┼──┼──│ 🔍 Document          │  │ │
│  │  │  💬 WCAG comment  │  │  │  │    controleren        │  │ │
│  │  └───────────────────┘  │  │  └──────────┬───────────┘  │ │
│  │  ┌───────────────────┐  │  │             │              │ │
│  │  │ Afbeelding        │  │  │  ┌──────────▼───────────┐  │ │
│  │  │  💬 Alt-tekst     │  │  │  │ Samenvatting         │  │ │
│  │  │     ontbreekt     │  │  │  │ ❌ 3 fouten          │  │ │
│  │  └───────────────────┘  │  │  │ ⚠️ 4 waarschuwingen  │  │ │
│  │  ┌───────────────────┐  │  │  └──────────────────────┘  │ │
│  │  │ Heading H3        │  │  │  ┌──────────────────────┐  │ │
│  │  │  💬 Overgeslagen  │  │  │  │ 🔴 Alt-tekst mist   │──┼─┼──► Klik = navigeer
│  │  │     H2 niveau     │  │  │  │ 🟡 Heading H1→H3   │  │ │    naar locatie
│  │  └───────────────────┘  │  │  │ 🔵 ...              │  │ │
│  └─────────────────────────┘  │  └──────────────────────┘  │ │
│                               └────────────────────────────┘ │
└───────────────────┬──────────────────────────────────────────┘
                    │
                    │  HTTP POST (multipart/form-data)
                    │  Header: source.application = "ms-word"
                    │
                    ▼
┌──────────────────────────────────────────────────────────────┐
│                     APACHE NIFI                               │
│                                                               │
│   ListenHTTP (:8443/wcag/check)                               │
│       │                                                       │
│       ▼                                                       │
│   RouteOnAttribute [source.application = "ms-word"]           │
│       │                                                       │
│       ▼                                                       │
│   WcagAnnotateDocument                                        │
│       ├── annotated (.docx met comments)                      │
│       ├── report (JSON)                                       │
│       └── failure                                             │
└──────────────────────────────────────────────────────────────┘
```

## Functionaliteit

### Taskpane
- **Document controleren** — Stuurt het volledige .docx naar NiFi en toont
  bevindingen in een interactieve lijst
- **Inline annotaties** — Plaatst WCAG-bevindingen als Word comments op de
  relevante paragrafen
- **Navigatie** — Klik op een bevinding om naar de locatie in het document
  te springen
- **Filteren** — Filter bevindingen op severity (fouten/waarschuwingen/info)
- **Annotaties wissen** — Verwijder alle WCAG-comments met één klik

### Ribbon
- **WCAG Controle** knop — Opent het taskpane
- **Snelle Check** knop — Voert direct een controle uit zonder taskpane

### Instellingen
- NiFi endpoint URL (configureerbaar per omgeving)
- Timeout instelling
- Persistent opgeslagen in browser localStorage

## Projectstructuur

```
wcag-word-addin/
├── manifest.xml                     # Office Add-in manifest (ribbon, taskpane)
├── package.json
├── tsconfig.json
├── config/
│   ├── webpack.common.js            # Gedeelde webpack configuratie
│   ├── webpack.dev.js               # Dev server (HTTPS, port 3000)
│   └── webpack.prod.js              # Productie build
└── src/
    ├── assets/                      # Iconen (16/32/64/80px)
    ├── services/
    │   ├── nifiClient.ts            # NiFi HTTP API client + types
    │   └── wordHandler.ts           # Office.js ↔ NiFi brug
    ├── taskpane/
    │   ├── taskpane.html            # Taskpane UI (Fluent UI)
    │   ├── taskpane.css             # Stijlen (Fluent UI consistent)
    │   └── taskpane.ts              # UI logica + event handlers
    └── commands/
        ├── commands.html            # Ribbon command loader
        └── commands.ts              # Quick-check functie
```

## Installatie & Ontwikkeling

### Vereisten
- Node.js 18+ (LTS)
- Microsoft Word (desktop of web)
- De NiFi WCAG Checker backend draaiend op `https://localhost:8443`

### Setup

```bash
# Kloon en installeer
cd wcag-word-addin
npm install

# Start dev server (HTTPS op port 3000)
npm run dev

# Sideload in Word (desktop)
npm run sideload
```

### Sideloading

**Word Desktop (Windows/Mac):**
1. Open Word
2. Ga naar Invoegen → Mijn invoegtoepassingen → Mijn invoegtoepassingen uploaden
3. Selecteer `manifest.xml`
4. De knop "WCAG Controle" verschijnt op het Home-tabblad

**Word Online:**
1. Open Word Online
2. Ga naar Invoegen → Office-invoegtoepassingen → Mijn invoegtoepassingen uploaden
3. Selecteer `manifest.xml`

### Productie build

```bash
npm run build
```

Output verschijnt in `dist/`. Deploy de inhoud naar een webserver met
HTTPS en pas de URL's in `manifest.xml` aan.

## Communicatie met NiFi

### Request (Add-in → NiFi)

```http
POST /wcag/check HTTP/1.1
Host: nifi-server:8443
Content-Type: multipart/form-data; boundary=...
source.application: ms-word
source.document.id: doc-2024-0042

--boundary
Content-Disposition: form-data; name="file"; filename="document.docx"
Content-Type: application/vnd.openxmlformats-officedocument.wordprocessingml.document

<binary docx data>
--boundary--
```

### Response (NiFi → Add-in)

**Optie A: Geannoteerd document** (bij `source.application = "ms-word"`)
```http
HTTP/1.1 200 OK
Content-Type: application/vnd.openxmlformats-officedocument.wordprocessingml.document
X-Wcag-Status: FAIL
X-Wcag-Report: <base64-encoded JSON rapport>

<binary annotated docx>
```

**Optie B: JSON-rapport** (standaard)
```http
HTTP/1.1 200 OK
Content-Type: application/json

{
  "documentId": "doc-2024-0042",
  "summary": { "errors": 3, "warnings": 4, ... },
  "findings": [ ... ]
}
```

## NiFi Flow configuratie

Voor de Word Add-in use case, configureer NiFi als volgt:

```
ListenHTTP (:8443/wcag/check)
    │
    ├── [source.application = "ms-word"]
    │       │
    │       ▼
    │   WcagAnnotateDocument
    │       ├── annotated → HandleHttpResponse (200, .docx body)
    │       ├── report    → PutFile (archivering)
    │       └── failure   → HandleHttpResponse (500)
    │
    └── [anders]
            │
            ▼
        WcagAccessibilityCheck
            ├── report   → HandleHttpResponse (200, JSON)
            ├── original → PutFile (archivering)
            └── failure  → HandleHttpResponse (500)
```

## Toegankelijkheid van de Add-in zelf

De add-in is zelf ook gebouwd met toegankelijkheid in gedachten:

- Alle interactieve elementen zijn keyboard-navigeerbaar
- ARIA labels op bevinding-kaarten
- High-contrast modus ondersteuning (`forced-colors`)
- `prefers-reduced-motion` respecteert verminderde animaties
- Semantische HTML structuur
- Focus-visible stijlen op alle interactieve elementen

## Licentie

Copyright © 2025, bijdragers aan het WCAG Accessibility Checker project.

Gelicenseerd onder de [European Union Public Licence v1.2 (EUPL-1.2)](../LICENSE).
