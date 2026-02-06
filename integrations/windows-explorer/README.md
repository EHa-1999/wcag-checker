# WCAG Toegankelijkheidscontrole — Windows Verkenner Extensie

[![License: EUPL-1.2](https://img.shields.io/badge/License-EUPL--1.2-blue.svg)](https://opensource.org/license/EUPL-1.2)
[![.NET 8](https://img.shields.io/badge/.NET-8.0-purple.svg)](https://dotnet.microsoft.com/)
[![Windows 10/11](https://img.shields.io/badge/Windows-10%2F11-blue.svg)](https://www.microsoft.com/windows)

Windows Verkenner shell extensie die een **"WCAG Toegankelijkheid"** optie toevoegt
aan het rechtermuisknopmenu van `.docx` bestanden. Controleert documenten op
WCAG 2.1 AA toegankelijkheid via de [NiFi WCAG Checker](../nifi-wcag-checker/) backend.

> **Voor de Nederlandse overheid** — Deze extensie is onderdeel van het
> WCAG-toegankelijkheidsproject, conform de Wet digitale overheid (Wdo).

## Architectuuroverzicht

```
┌──────────────────────────────────────────────────────────────┐
│                   WINDOWS VERKENNER                           │
│                                                               │
│  📁 Documenten/                                              │
│  ├── 📄 beleidsnota.docx                                    │
│  ├── 📄 jaarverslag.docx            Rechtermuisknopmenu:    │
│  └── 📄 raadsvoorstel.docx         ┌──────────────────────┐ │
│                                      │ Openen               │ │
│        [rechtermuisklik]             │ Bewerken             │ │
│              │                       │ ──────────────────── │ │
│              └──────────────────────▶│ WCAG Toegankelijkh.▶ │ │
│                                      │  ├ WCAG Controleren  │ │
│                                      │  ├ Controleren +     │ │
│                                      │  │   rapport opslaan │ │
│                                      │  ├────────────────── │ │
│                                      │  ├ Verbinding testen │ │
│                                      │  └ Instellingen...   │ │
│                                      └──────────────────────┘ │
└───────────────────┬──────────────────────────────────────────┘
                    │
                    │  1. .docx lezen van schijf
                    │  2. HTTP POST (multipart/form-data)
                    │     Header: source.application = "windows-explorer"
                    │  3. JSON-rapport ontvangen
                    │  4. Resultaatvenster tonen
                    │
                    ▼
┌──────────────────────────────────────────────────────────────┐
│                     APACHE NIFI                               │
│                                                               │
│   ListenHTTP (:8443/wcag/check)                               │
│       │                                                       │
│       ▼                                                       │
│   RouteOnAttribute                                            │
│       │  [source.application = "windows-explorer"]            │
│       ▼                                                       │
│   WcagAccessibilityCheck                                      │
│       ├── report (JSON-rapport) ──▶ HTTP Response             │
│       ├── original (archivering)                              │
│       └── failure                                             │
└──────────────────────────────────────────────────────────────┘
```

## Functionaliteit

### Contextmenu: WCAG Toegankelijkheid

| Menuoptie | Beschrijving |
|---|---|
| **WCAG Controleren** | Volledige WCAG-controle met resultaatvenster |
| **Controleren en rapport opslaan** | Controle + JSON-rapport opslaan naast het document |
| **Verbinding testen** | Test of de NiFi-service bereikbaar is |
| **Instellingen...** | Configureer endpoint URL en timeout |

### Resultaatvenster

Het resultaatvenster toont na controle:

- **Samenvattingsbalk** met status (✅ PASS / ⚠️ REVIEW / ❌ FAIL) en totalen
- **Tabbladen** per severity: Alle bevindingen, Fouten, Waarschuwingen, Informatie
- **Detail-panel** bij selectie: beschrijving, aanbeveling, locatie en WCAG-criterium
- **Rapport opslaan** knop voor export als JSON

### Meervoudige selectie

Selecteer meerdere `.docx` bestanden en controleer ze in één keer. Het
overzichtsvenster toont per bestand de status en dubbelklik opent het
gedetailleerde rapport.

### Rapport opslaan

Het rapport wordt als JSON opgeslagen naast het originele document:
```
beleidsnota.docx  →  beleidsnota.wcag-rapport.json
```

## Projectstructuur

```
wcag-explorer-ext/
├── src/
│   ├── WcagExplorerExtension.csproj   # .NET 8 project (EnableComHosting)
│   ├── ShellExtension/
│   │   └── WcagContextMenuHandler.cs  # SharpShell context menu handler
│   ├── NifiClient/
│   │   └── WcagCheckerClient.cs       # HTTP client + rapport-model
│   ├── UI/
│   │   ├── ResultForm.cs              # Resultaatvenster (enkel bestand)
│   │   ├── MultiResultForm.cs         # Overzicht (meerdere bestanden)
│   │   ├── SettingsForm.cs            # Instellingen
│   │   └── ProgressForm.cs            # Voortgangsvenster
│   └── Resources/
│       ├── wcag-check.ico             # Contextmenu icoon
│       ├── wcag-pass.ico              # Status: PASS
│       ├── wcag-fail.ico              # Status: FAIL
│       └── wcag-review.ico            # Status: REVIEW
├── installer/
│   ├── Register.bat                   # Shell extension registratie
│   ├── Unregister.bat                 # Shell extension deregistratie
│   └── Install-SparsePackage.ps1      # Windows 11 contextmenu registratie
├── sparse-package/
│   └── AppxManifest.xml               # MSIX sparse package manifest
├── build.bat                          # Volledig build-script
├── LICENSE                            # EUPL-1.2
└── README.md
```

## Installatie

### Vereisten

- **Windows 10** of **Windows 11**
- **.NET 8 Runtime** (desktop)
- De **NiFi WCAG Checker** backend draaiend

### Methode 1: Bouwen vanuit broncode

```powershell
# Vereisten: .NET 8 SDK
cd wcag-explorer-ext
.\build.bat
```

Daarna:
1. Kopieer de inhoud van `dist/` naar een permanente locatie
   (bijv. `C:\Program Files\WcagExplorer\`)
2. Voer `Register.bat` uit **als Administrator**
3. Herstart Windows Verkenner

### Methode 2: Windows 11 contextmenu (aanvullend)

Voor het **nieuwe** Windows 11 contextmenu (niet alleen "Meer opties weergeven"):

```powershell
# Vereisten: gesigneerd .msix bestand (zie build.bat)
.\installer\Install-SparsePackage.ps1 -InstallPath "C:\Program Files\WcagExplorer"
```

> **Let op**: Het sparse package moet gesigneerd zijn met een certificaat
> dat vertrouwd wordt door de Windows-installatie. Voor ontwikkeling
> kan een zelf-gesigneerd certificaat worden gebruikt.

### Deïnstallatie

```powershell
# Windows 11 sparse package verwijderen
.\installer\Install-SparsePackage.ps1 -Uninstall

# Shell extension deregistreren (als Administrator)
.\installer\Unregister.bat
```

## Configuratie

### NiFi Endpoint

Standaard verbindt de extensie met `https://localhost:8443/wcag/check`.
Wijzig via:
- **Contextmenu**: WCAG Toegankelijkheid > Instellingen...
- **Bestand**: `%LOCALAPPDATA%\WcagExplorer\settings.json`

```json
{
    "endpoint": "https://nifi-server.intern:8443/wcag/check",
    "timeout": 60
}
```

### NiFi Flow configuratie

De extensie stuurt `source.application: windows-explorer` als header.
NiFi routeert dit naar de standaard JSON-rapport flow:

```
ListenHTTP (:8443/wcag/check)
    │
    ├── [source.application = "windows-explorer"]
    │       │
    │       ▼
    │   WcagAccessibilityCheck
    │       ├── report   → HandleHttpResponse (200, JSON)
    │       ├── original → PutFile (archivering)
    │       └── failure  → HandleHttpResponse (500)
    │
    ├── [source.application = "ms-word"]
    │       │
    │       ▼
    │   WcagAnnotateDocument (met inline comments)
    │
    └── [source.application = "libreoffice"]
            │
            ▼
        WcagAccessibilityCheck (JSON-rapport)
```

## Technische details

### Waarom SharpShell + .NET 8?

De klassieke aanbeveling is om shell extensions in C++ te schrijven
(Raymond Chen: "Do not write in-process shell extensions in managed code").
Sinds .NET 4+ en met name .NET 8 met in-process side-by-side hosting
is deze beperking grotendeels vervallen. SharpShell met `EnableComHosting`
in .NET 8 biedt:

- **Eenvoud**: C# in plaats van COM/ATL boilerplate
- **Dezelfde JSON-types** als de Word Add-in (nifiClient.ts) en LibreOffice extensie
- **Windows Forms** voor de resultaat-UI, geen externe dependencies
- **Compatibiliteit** met zowel Windows 10 (registry-based) als Windows 11 (sparse package)

### Windows 10 vs Windows 11

| Aspect | Windows 10 | Windows 11 |
|---|---|---|
| **Contextmenu** | Direct zichtbaar | Onder "Meer opties weergeven" |
| **Win11 nieuw menu** | n.v.t. | Via Sparse Package + IExplorerCommand |
| **Registratie** | Register.bat | Register.bat + Install-SparsePackage.ps1 |
| **Vereisten** | .NET 8 Runtime | .NET 8 Runtime + gesigneerd .msix |

### Verschil met de Office-plugins

| Aspect | Word Add-in | LibreOffice Extensie | **Explorer Extensie** |
|---|---|---|---|
| **Technologie** | Office.js (TypeScript) | Python UNO API | C# .NET 8 + SharpShell |
| **Rapportformaat** | Geannoteerd .docx + JSON | JSON + Writer comments | **Alleen JSON** |
| **source.application** | `ms-word` | `libreoffice` | **`windows-explorer`** |
| **UI** | Taskpane in Word | Dialoog + annotaties | **Resultaatvenster (WinForms)** |
| **Annotaties** | In document (comments) | In document (comments) | **Niet (extern rapport)** |
| **Meervoudige selectie** | Nee (één document) | Nee (één document) | **Ja** |

### SSL/TLS

De HTTP client vertrouwt standaard self-signed certificaten, typisch
voor interne NiFi-installaties. Voor productie wordt aanbevolen om een
geldig certificaat te gebruiken of het vertrouwen te beperken via
`ServerCertificateCustomValidationCallback`.

## Compatibiliteit

| Platform | Status |
|---|---|
| Windows 11 (nieuw contextmenu) | ✅ Via Sparse Package |
| Windows 11 ("Meer opties weergeven") | ✅ Via Register.bat |
| Windows 10 | ✅ Volledig ondersteund |
| Windows Server 2019+ | ✅ Ondersteund |
| ARM64 | ⚠️ Niet getest |

## Licentie

Copyright © 2025, bijdragers aan het WCAG Accessibility Checker project.

Gelicenseerd onder de [European Union Public Licence v1.2 (EUPL-1.2)](LICENSE).
