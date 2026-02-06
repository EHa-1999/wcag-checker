# WCAG Toegankelijkheidscontrole — Linux Bestandsbeheerder Integratie

[![License: EUPL-1.2](https://img.shields.io/badge/License-EUPL--1.2-blue.svg)](https://opensource.org/license/EUPL-1.2)
[![Bash](https://img.shields.io/badge/Bash-4.0%2B-green.svg)](https://www.gnu.org/software/bash/)
[![Python 3.8+](https://img.shields.io/badge/Python-3.8%2B-blue.svg)](https://www.python.org/)

Linux bestandsbeheerder integratie die een **"WCAG Toegankelijkheid"** optie toevoegt
aan het rechtermuisknopmenu van `.docx` bestanden. Ondersteunt **Nemo**, **Nautilus
(GNOME Files)**, **Dolphin (KDE)** en **Thunar (Xfce)**.

Controleert documenten op WCAG 2.1 AA toegankelijkheid via de
[NiFi WCAG Checker](../nifi-wcag-checker/) backend.

> **Voor de Nederlandse overheid** — Deze integratie is onderdeel van het
> WCAG-toegankelijkheidsproject, conform de Wet digitale overheid (Wdo).

## Architectuuroverzicht

```
┌──────────────────────────────────────────────────────────────┐
│               LINUX BESTANDSBEHEERDER                         │
│                                                               │
│  📁 Documenten/                                              │
│  ├── 📄 beleidsnota.docx                                    │
│  ├── 📄 jaarverslag.docx                                    │
│  └── 📄 raadsvoorstel.docx                                  │
│                                                               │
│        [rechtermuisklik]                                      │
│              │                                                │
│   ┌──────────┴───────────────────────────────────────┐       │
│   │  Nemo        │ Nautilus     │ Dolphin  │ Thunar  │       │
│   │  .nemo_action│ nautilus-    │ .desktop │ uca.xml │       │
│   │              │ python ext.  │ service  │         │       │
│   └──────────────┴──────────────┴──────────┴─────────┘       │
│              │                                                │
│              ▼                                                │
│     ~/.local/bin/wcag-check.sh  (gedeeld kernscript)         │
│              │                                                │
│              │  1. curl POST (multipart/form-data)            │
│              │     Header: source.application =               │
│              │             "linux-filemanager"                 │
│              │  2. JSON-rapport ontvangen                     │
│              │  3. Resultaat tonen via zenity/kdialog          │
│              │                                                │
└──────────────┼────────────────────────────────────────────────┘
               │
               ▼
┌──────────────────────────────────────────────────────────────┐
│                     APACHE NIFI                               │
│                                                               │
│   ListenHTTP (:8443/wcag/check)                               │
│       │                                                       │
│       ▼                                                       │
│   WcagAccessibilityCheck                                      │
│       ├── report (JSON) ──▶ HTTP Response                     │
│       ├── original (archivering)                              │
│       └── failure                                             │
└──────────────────────────────────────────────────────────────┘
```

## Ondersteunde bestandsbeheerders

| Bestandsbeheerder | Desktop | Integratiemethode | Status |
|---|---|---|---|
| **Nemo** | Cinnamon (Linux Mint) | `.nemo_action` bestanden | ✅ Volledig |
| **Nautilus** (GNOME Files) | GNOME (Ubuntu, Fedora) | `nautilus-python` extensie | ✅ Volledig |
| **Dolphin** | KDE Plasma (Kubuntu, openSUSE) | `.desktop` service menu | ✅ Volledig |
| **Thunar** | Xfce (Xubuntu, Manjaro Xfce) | `uca.xml` custom actions | ✅ Volledig |

## Functionaliteit

### Contextmenu: WCAG Toegankelijkheid

| Menuoptie | Beschrijving |
|---|---|
| **WCAG Controleren** | Volledige WCAG-controle met resultaatvenster |
| **Controleren + Rapport opslaan** | Controle + JSON-rapport opslaan naast het document |
| **Verbinding testen** | Test of de NiFi-service bereikbaar is |
| **Instellingen...** | Configureer endpoint URL en timeout |

### Resultaatweergave

- **GTK (zenity)** — Voor GNOME, Cinnamon, Xfce, MATE omgevingen
- **KDE (kdialog)** — Voor KDE Plasma omgevingen
- **Terminal fallback** — Als geen GUI-tool beschikbaar is
- **Desktop notificaties** — Via `notify-send` tijdens verwerking

### Meervoudige selectie

Selecteer meerdere `.docx` bestanden en controleer ze in één keer.
Het overzichtsvenster toont per bestand de status.

## Projectstructuur

```
wcag-linux-filemanager/
├── scripts/
│   └── wcag-check.sh                  # Gedeeld kernscript (curl + GUI)
├── nemo/
│   ├── wcag-check.nemo_action          # Nemo: Controleren
│   ├── wcag-check-save.nemo_action     # Nemo: Controleren + opslaan
│   ├── wcag-test.nemo_action           # Nemo: Verbinding testen
│   └── wcag-settings.nemo_action       # Nemo: Instellingen
├── nautilus/
│   └── wcag_nautilus_extension.py      # Nautilus: Python MenuProvider
├── dolphin/
│   └── wcag-check.desktop             # Dolphin: Service menu
├── thunar/
│   └── install-thunar-actions.sh       # Thunar: uca.xml installer
├── install.sh                          # Universele installer
├── LICENSE                             # EUPL-1.2
└── README.md
```

## Installatie

### Snelle installatie (automatisch)

```bash
# Detecteert automatisch je bestandsbeheerder(s)
chmod +x install.sh
./install.sh
```

### Per bestandsbeheerder

```bash
./install.sh --nemo       # Alleen Nemo
./install.sh --nautilus   # Alleen GNOME Files
./install.sh --dolphin    # Alleen Dolphin
./install.sh --thunar     # Alleen Thunar
./install.sh --all        # Alles
```

### Handmatige installatie

**Kernscript (altijd nodig):**
```bash
cp scripts/wcag-check.sh ~/.local/bin/
chmod +x ~/.local/bin/wcag-check.sh
```

**Nemo:**
```bash
cp nemo/*.nemo_action ~/.local/share/nemo/actions/
```

**Nautilus:**
```bash
# Vereiste: python3-nautilus pakket
cp nautilus/wcag_nautilus_extension.py \
   ~/.local/share/nautilus-python/extensions/
nautilus -q  # Herstart Nautilus
```

**Dolphin:**
```bash
mkdir -p ~/.local/share/kio/servicemenus
cp dolphin/wcag-check.desktop ~/.local/share/kio/servicemenus/
```

**Thunar:**
```bash
bash thunar/install-thunar-actions.sh
thunar -q && thunar &
```

### Systeembrede installatie (alle gebruikers)

```bash
sudo cp scripts/wcag-check.sh /usr/local/bin/

# Nemo
sudo cp nemo/*.nemo_action /usr/share/nemo/actions/

# Dolphin
sudo cp dolphin/wcag-check.desktop /usr/share/kio/servicemenus/
```

### Deïnstallatie

```bash
./install.sh --uninstall
```

## Vereisten

### Verplicht

| Package | Beschrijving |
|---|---|
| `bash` (4.0+) | Shell voor het kernscript |
| `curl` | HTTP communicatie met NiFi |

### Aanbevolen

| Package | Beschrijving |
|---|---|
| `jq` | JSON parsing voor gedetailleerde bevindingen |
| `zenity` | GTK-dialogen (GNOME/Cinnamon/Xfce) |
| `kdialog` | KDE-dialogen (KDE Plasma) |
| `libnotify` / `notify-send` | Desktop notificaties |

### Per bestandsbeheerder

| Bestandsbeheerder | Extra dependency |
|---|---|
| Nemo | — (geen extra) |
| Nautilus | `python3-nautilus` (nautilus-python) |
| Dolphin | — (geen extra) |
| Thunar | — (geen extra) |

Installatie van dependencies:
```bash
# Ubuntu/Debian
sudo apt install curl jq zenity python3-nautilus

# Fedora
sudo dnf install curl jq zenity nautilus-python

# Arch Linux
sudo pacman -S curl jq zenity python-nautilus

# openSUSE (KDE)
sudo zypper install curl jq kdialog
```

## Configuratie

### NiFi Endpoint

Standaard verbindt het script met `https://localhost:8443/wcag/check`.
Wijzig via:

- **Contextmenu**: WCAG Instellingen...
- **Bestand**: `~/.config/wcag-checker/settings.conf`
- **Environment variabele**: `WCAG_ENDPOINT=https://...`

```bash
# ~/.config/wcag-checker/settings.conf
WCAG_ENDPOINT="https://nifi-server.intern:8443/wcag/check"
WCAG_TIMEOUT=60
```

### NiFi Flow configuratie

Het script stuurt `source.application: linux-filemanager` als header.
NiFi routeert dit naar de standaard JSON-rapport flow:

```
ListenHTTP (:8443/wcag/check)
    │
    ├── [source.application = "linux-filemanager"]
    │       ▼
    │   WcagAccessibilityCheck → JSON-rapport
    │
    ├── [source.application = "windows-explorer"]
    │       ▼
    │   WcagAccessibilityCheck → JSON-rapport
    │
    ├── [source.application = "ms-word"]
    │       ▼
    │   WcagAnnotateDocument → Geannoteerd .docx
    │
    └── [source.application = "libreoffice"]
            ▼
        WcagAccessibilityCheck → JSON-rapport
```

## Technische details

### Ontwerp: gedeeld kernscript

Alle bestandsbeheerders roepen hetzelfde `wcag-check.sh` kernscript aan.
Dit is een bewuste keuze:

- **Eén codebase** voor de NiFi-communicatie, JSON-parsing en GUI-logica
- **Consistente ervaring** ongeacht de bestandsbeheerder
- **Eenvoudig onderhoud** — fixes gelden voor alle integraties
- **Geen compilatie** — puur bash + standaard Linux tools

### Integratiemethoden per bestandsbeheerder

**Nemo** gebruikt `.nemo_action` bestanden — een INI-achtig formaat met
`Exec=<script %F>` voor het aanroepen van scripts. De `Extensions=docx;`
regel filtert op bestandstype.

**Nautilus** gebruikt `nautilus-python` — een Python extensie die
`Nautilus.MenuProvider` implementeert. Dit is de meest geavanceerde
integratie: MIME-type filtering, aparte menu-items voor selectie vs.
achtergrond, en threading voor non-blocking UI.

**Dolphin** gebruikt `.desktop` service menus — het standaard
freedesktop.org formaat. `MimeType=application/vnd.openxml...` filtert
op bestandstype, `X-KDE-Submenu` groepeert de acties in een submenu.

**Thunar** gebruikt `uca.xml` — een XML-bestand met custom actions.
Het installatiescript voegt de acties toe via `sed`.

### JSON-parsing fallback

Het script gebruikt `jq` als dat beschikbaar is voor volledige
JSON-parsing met geformatteerde bevindingen. Als `jq` ontbreekt,
valt het terug op `grep` met reguliere expressies voor de
basis-samenvatting (fouten/waarschuwingen/info).

### SSL/TLS

`curl --insecure` wordt gebruikt voor self-signed certificaten, typisch
voor interne NiFi-installaties. Verwijder `--insecure` uit het
kernscript als je een geldig certificaat gebruikt.

## Verschil met de andere integraties

| Aspect | Word Add-in | LibreOffice Ext. | Windows Verkenner | **Linux FM** |
|---|---|---|---|---|
| **Technologie** | Office.js (TS) | Python UNO | C# .NET 8 | **Bash + Python** |
| **source.application** | `ms-word` | `libreoffice` | `windows-explorer` | **`linux-filemanager`** |
| **GUI** | Taskpane | Dialoog | WinForms | **zenity/kdialog** |
| **Annotaties** | In document | In document | Nee (rapport) | **Nee (rapport)** |
| **Meervoudig** | Nee | Nee | Ja | **Ja** |
| **Dependencies** | Node.js, npm | Geen | .NET 8 | **curl (+ jq aanbevolen)** |

## Compatibiliteit

| Distributie | Desktop | Bestandsbeheerder | Status |
|---|---|---|---|
| Linux Mint 21+ | Cinnamon | Nemo | ✅ |
| Ubuntu 22.04+ | GNOME | Nautilus | ✅ |
| Fedora 38+ | GNOME | Nautilus | ✅ |
| Kubuntu / KDE Neon | KDE Plasma | Dolphin | ✅ |
| openSUSE Tumbleweed | KDE Plasma | Dolphin | ✅ |
| Xubuntu / Manjaro Xfce | Xfce | Thunar | ✅ |
| Debian 12+ | Div. | Div. | ✅ |
| Arch Linux | Div. | Div. | ✅ |

## Licentie

Copyright © 2025, bijdragers aan het WCAG Accessibility Checker project.

Gelicenseerd onder de [European Union Public Licence v1.2 (EUPL-1.2)](LICENSE).
