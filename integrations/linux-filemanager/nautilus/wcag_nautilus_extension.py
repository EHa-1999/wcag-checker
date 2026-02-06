"""
WCAG Toegankelijkheidscontrole — Nautilus (GNOME Files) Extensie

Python-extensie voor GNOME Files (Nautilus) die een "WCAG Controleren"
optie toevoegt aan het rechtermuisknopmenu van .docx bestanden.

Installatie:
    pip install nautilus-python  (of: apt install python3-nautilus)
    cp wcag_nautilus_extension.py ~/.local/share/nautilus-python/extensions/

Onderdeel van het WCAG-toegankelijkheidsproject voor de Nederlandse overheid.
Licentie: EUPL-1.2
"""

import os
import subprocess
import threading
from pathlib import Path
from urllib.parse import unquote, urlparse

from gi import require_version

require_version("Nautilus", "4.0")
require_version("GObject", "2.0")

from gi.repository import GObject, Nautilus


# Pad naar het wcag-check.sh script
WCAG_SCRIPT = os.path.expanduser("~/.local/bin/wcag-check.sh")

# Ondersteunde MIME-types
SUPPORTED_MIMETYPES = {
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
}

# Ondersteunde extensies (fallback als MIME-type niet beschikbaar is)
SUPPORTED_EXTENSIONS = {".docx"}


def _uri_to_path(uri: str) -> str:
    """Converteer een file:// URI naar een lokaal pad."""
    parsed = urlparse(uri)
    return unquote(parsed.path)


def _is_docx(file_info) -> bool:
    """Controleer of een Nautilus FileInfo een .docx bestand is."""
    mime = file_info.get_mime_type()
    if mime in SUPPORTED_MIMETYPES:
        return True

    # Fallback op extensie
    uri = file_info.get_uri()
    path = _uri_to_path(uri)
    return Path(path).suffix.lower() in SUPPORTED_EXTENSIONS


def _run_wcag_script(args: list[str]) -> None:
    """Voer het WCAG-script uit in een apart proces."""
    try:
        subprocess.Popen(
            [WCAG_SCRIPT] + args,
            start_new_session=True,
        )
    except FileNotFoundError:
        subprocess.Popen(
            ["zenity", "--error",
             "--title=WCAG Fout",
             "--text=Script niet gevonden: " + WCAG_SCRIPT,
             "--width=400"],
            start_new_session=True,
        )
    except Exception as e:
        subprocess.Popen(
            ["zenity", "--error",
             "--title=WCAG Fout",
             "--text=Fout bij uitvoeren: " + str(e),
             "--width=400"],
            start_new_session=True,
        )


class WcagMenuProvider(GObject.GObject, Nautilus.MenuProvider):
    """
    Nautilus MenuProvider die WCAG-controle opties toevoegt aan
    het contextmenu voor .docx bestanden.
    """

    def get_file_items(self, files: list) -> list:
        """Wordt aangeroepen wanneer bestanden geselecteerd worden."""

        # Alleen tonen als alle bestanden .docx zijn
        if not files:
            return []

        if not all(_is_docx(f) for f in files):
            return []

        paths = [_uri_to_path(f.get_uri()) for f in files]
        count = len(paths)

        items = []

        # ─── Hoofdoptie: WCAG Controleren ────────────────────────
        check_label = (
            f"WCAG Controleren ({count} bestanden)" if count > 1
            else "WCAG Controleren"
        )
        item_check = Nautilus.MenuItem(
            name="WcagExtension::check",
            label=check_label,
            tip="Controleer document(en) op WCAG 2.1 AA toegankelijkheid",
            icon="document-properties",
        )
        item_check.connect("activate", self._on_check, paths)
        items.append(item_check)

        # ─── Controleren + rapport opslaan ────────────────────────
        item_save = Nautilus.MenuItem(
            name="WcagExtension::check_save",
            label="WCAG Controleren + Rapport opslaan",
            tip="Controleer en sla het JSON-rapport op naast het document",
            icon="document-save",
        )
        item_save.connect("activate", self._on_check_save, paths)
        items.append(item_save)

        return items

    def get_background_items(self, current_folder) -> list:
        """Context menu opties voor de achtergrond (geen selectie)."""
        items = []

        # ─── Verbinding testen ────────────────────────────────────
        item_test = Nautilus.MenuItem(
            name="WcagExtension::test",
            label="WCAG Verbinding testen",
            tip="Test of de NiFi WCAG-service bereikbaar is",
            icon="network-transmit-receive",
        )
        item_test.connect("activate", self._on_test)
        items.append(item_test)

        # ─── Instellingen ─────────────────────────────────────────
        item_settings = Nautilus.MenuItem(
            name="WcagExtension::settings",
            label="WCAG Instellingen...",
            tip="Configureer het NiFi-endpoint",
            icon="preferences-system",
        )
        item_settings.connect("activate", self._on_settings)
        items.append(item_settings)

        return items

    # ─── Callbacks ────────────────────────────────────────────────────

    def _on_check(self, menu_item, paths):
        threading.Thread(
            target=_run_wcag_script,
            args=(paths,),
            daemon=True,
        ).start()

    def _on_check_save(self, menu_item, paths):
        threading.Thread(
            target=_run_wcag_script,
            args=(["--save-report"] + paths,),
            daemon=True,
        ).start()

    def _on_test(self, menu_item):
        threading.Thread(
            target=_run_wcag_script,
            args=(["--test"],),
            daemon=True,
        ).start()

    def _on_settings(self, menu_item):
        threading.Thread(
            target=_run_wcag_script,
            args=(["--settings"],),
            daemon=True,
        ).start()
