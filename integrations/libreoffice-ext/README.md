# WCAG Toegankelijkheidscontrole — LibreOffice Extensie

[![License: EUPL-1.2](https://img.shields.io/badge/License-EUPL--1.2-blue.svg)](https://opensource.org/license/EUPL-1.2)
[![LibreOffice 7.0+](https://img.shields.io/badge/LibreOffice-7.0%2B-green.svg)](https://www.libreoffice.org/)
[![Python UNO](https://img.shields.io/badge/Python-UNO%20API-blue.svg)](https://api.libreoffice.org/)

LibreOffice Writer extensie (.oxt) die documenten controleert op
WCAG 2.1 AA toegankelijkheid via de [NiFi WCAG Checker](../nifi-wcag-checker/) backend.

> **Voor de Nederlandse overheid** — Deze extensie is onderdeel van het
> WCAG-toegankelijkheidsproject, conform de Wet digitale overheid (Wdo).

## Architectuuroverzicht

```
┌──────────────────────────────────────────────────────────────┐
│                   LIBREOFFICE WRITER                          │
│                                                               │
│  ┌─────────────────────────┐                                 │
│  │       DOCUMENT          │    Menu: Extra                  │
│  │                         │    ┌──────────────────────────┐ │
│  │  ┌───────────────────┐  │    │ WCAG Toegankelijkheid  ▶ │ │
│  │  │ Paragraaf 1       │  │    │  ├ Document controleren  │ │
│  │  │  💬 WCAG comment  │  │    │  ├ Annotaties wissen     │ │
│  │  └───────────────────┘  │    │  ├──────────────────     │ │
│  │  ┌───────────────────┐  │    │  ├ Verbinding testen     │ │
│  │  │ Afbeelding        │  │    │  └ Instellingen...       │ │
│  │  │  💬 Alt-tekst     │  │    └──────────────────────────┘ │
│  │  │     ontbreekt     │  │                                 │
│  │  └───────────────────┘  │    Toolbar:                     │
│  └─────────────────────────┘    [WCAG Controle] [WCAG Wissen]│
│                                                               │
└───────────────────┬──────────────────────────────────────────┘
                    │
                    │  1. Opslaan als .docx (tijdelijk)
                    │  2. HTTP POST (multipart/form-data)
                    │     Header: source.application = "libreoffice"
                    │  3. JSON-rapport ontvangen
                    │  4. Annotaties plaatsen via UNO API
                    │
                    ▼
┌──────────────────────────────────────────────────────────────┐
│                     APACHE NIFI                               │
│                                                               │
│   ListenHTTP (:8443/wcag/check)                               │
│       │                                                       │
│       ▼                                                       │
│   WcagAccessibilityCheck                                      │
│       ├── report (JSON met bevindingen + locaties)            │
│       ├── original (archivering)                              │
│       └── failure                                             │
└──────────────────────────────────────────────────────────────┘
```

## Functionaliteit

### Menu: Extra > WCAG Toegankelijkheid
| Menuoptie | Beschrijving |
|---|---|
| **Document controleren** | Volledige WCAG-controle: opslaan → versturen → annotaties |
| **Annotaties wissen** | Verwijder alle WCAG-comments uit het document |
| **Verbinding testen** | Test of de NiFi-service bereikbaar is |
| **Instellingen...** | Configureer endpoint URL en timeout |

### Toolbar
Twee knoppen worden automatisch toegevoegd aan de werkbalk:
- **WCAG Controle** — Voert de volledige controle uit
- **WCAG Wissen** — Wist alle WCAG-annotaties

### Annotaties
Bevindingen worden geplaatst als LibreOffice Writer comments via
`com.sun.star.text.textfield.Annotation`:
- Auteur: "WCAG Toegankelijkheidscontrole"
- Samenvattingscomment op eerste paragraaf
- Per-bevinding comments op de relevante paragrafen
- Bij meerdere bevindingen op één locatie: gecombineerd comment

## Extensiestructuur

```
wcag-libreoffice-ext/
├── META-INF/
│   └── manifest.xml               # UNO component + Addons registratie
├── python/
│   ├── wcag_checker.py             # Hoofd UNO component (XJobExecutor)
│   └── pythonpath/
│       ├── nifi_client.py          # NiFi HTTP client (urllib, geen deps)
│       └── writer_annotator.py     # UNO Annotation API wrapper
├── pkg-description/
│   ├── pkg-description.nl          # Nederlandse beschrijving
│   └── pkg-description.en          # Engelse beschrijving
├── Addons.xcu                      # Menu en toolbar configuratie
├── description.xml                 # Extensie metadata
├── LICENSE                         # EUPL-1.2
├── build.sh                        # Bouw het .oxt bestand
└── README.md
```

## Installatie

### Methode 1: .oxt bestand (aanbevolen)

```bash
# Bouw het .oxt bestand
./build.sh

# Of handmatig
zip -r wcag-checker.oxt META-INF/ python/ pkg-description/ \
    Addons.xcu description.xml LICENSE
```

Daarna in LibreOffice:
1. **Extra** > **Extensiebeheer...**
2. Klik **Toevoegen...**
3. Selecteer `wcag-checker.oxt`
4. **Herstart LibreOffice**

### Methode 2: Command-line

```bash
# Linux/Mac
libreoffice --headless --norestore unopkg add wcag-checker.oxt

# Of via unopkg direct
unopkg add wcag-checker.oxt
```

### Methode 3: Ontwikkeling (zonder installatie)

Voor ontwikkeling kun je de Python-bestanden direct plaatsen:

```bash
# Linux
cp -r python/* ~/.config/libreoffice/4/user/Scripts/python/

# Mac
cp -r python/* ~/Library/Application\ Support/LibreOffice/4/user/Scripts/python/
```

## Configuratie

### NiFi Endpoint

Standaard verbindt de extensie met `https://localhost:8443/wcag/check`.
Wijzig via:
- **Menu**: Extra > WCAG Toegankelijkheid > Instellingen...
- **Bestand**: `/tmp/wcag_lo_settings.json`

```json
{
    "endpoint": "https://nifi-server.intern:8443/wcag/check",
    "timeout": 60
}
```

### NiFi Flow configuratie

Voor LibreOffice documenten stuurt de extensie `source.application: libreoffice`.
NiFi routeert dit naar de standaard JSON-rapport flow:

```
ListenHTTP (:8443/wcag/check)
    │
    ├── [source.application = "libreoffice"]
    │       │
    │       ▼
    │   WcagAccessibilityCheck
    │       ├── report   → HandleHttpResponse (200, JSON)
    │       ├── original → PutFile (archivering)
    │       └── failure  → HandleHttpResponse (500)
    │
    └── [source.application = "ms-word"]
            │
            ▼
        WcagAnnotateDocument (met inline comments)
```

## Technische details

### Geen externe Python dependencies

De extensie gebruikt uitsluitend:
- **LibreOffice's ingebouwde Python** (3.8+)
- **UNO API** voor document-interactie
- **urllib** (stdlib) voor HTTP communicatie
- **json** (stdlib) voor rapport-parsing

Dit maakt installatie op overheids-werkplekken eenvoudig:
geen pip, geen virtualenv, geen extra packages.

### Document flow

1. Document wordt opgeslagen als tijdelijk `.docx` via `storeToURL()` met
   filter "MS Word 2007 XML" (NiFi processor verwacht `.docx`)
2. Multipart POST naar NiFi met `urllib.request`
3. JSON-rapport geparsed en bevindingen gegroepeerd per paragraaf-index
4. Annotaties geplaatst via `com.sun.star.text.textfield.Annotation`
5. Tijdelijk bestand wordt verwijderd

### Annotatie API

```python
# Annotatie aanmaken
annotation = doc.createInstance("com.sun.star.text.textfield.Annotation")
annotation.setPropertyValue("Author", "WCAG Toegankelijkheidscontrole")
annotation.setPropertyValue("Content", "Bevinding tekst...")
annotation.setPropertyValue("DateTimeValue", dt_struct)

# Koppelen aan paragraaf
text.insertTextContent(paragraph.getStart(), annotation, False)
```

## Compatibiliteit

| Platform | LibreOffice | Status |
|---|---|---|
| Linux (Ubuntu/Debian/RHEL) | 7.0+ | ✅ Volledig ondersteund |
| Windows | 7.0+ | ✅ Volledig ondersteund |
| macOS | 7.0+ | ✅ Volledig ondersteund |
| LibreOffice Online | n.v.t. | ⚠️ Niet ondersteund (geen extensies) |

## Licentie

Copyright © 2025, bijdragers aan het WCAG Accessibility Checker project.

Gelicenseerd onder de [European Union Public Licence v1.2 (EUPL-1.2)](LICENSE).
