# -*- coding: utf-8 -*-
"""
WCAG Toegankelijkheidscontrole — LibreOffice Extension
~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~

Hoofd-module van de LibreOffice extensie. Implementeert:
  - XJobExecutor interface voor menu/toolbar integratie
  - WCAG-controle workflow: opslaan → versturen → rapport → annoteren
  - Dialoogvenster voor instellingen en resultaten

Licentie: EUPL-1.2
"""

import uno
import unohelper
import os
import sys
import json
import tempfile
from com.sun.star.task import XJobExecutor
from com.sun.star.beans import PropertyValue
from com.sun.star.awt import MessageBoxButtons, MessageBoxType

# Voeg pythonpath toe zodat we de submodules kunnen importeren
_ext_path = os.path.dirname(os.path.abspath(__file__))
_pypath = os.path.join(_ext_path, "pythonpath")
if _pypath not in sys.path:
    sys.path.insert(0, _pypath)

from nifi_client import (
    check_document,
    save_document_temp,
    configure,
    get_config,
    check_connection,
    NifiConnectionError,
    NifiCheckError,
)
from writer_annotator import (
    annotate_document,
    clear_annotations,
    navigate_to_paragraph,
)

# ─── Configuratie persistence ────────────────────────────────────────────

_SETTINGS_FILE = os.path.join(tempfile.gettempdir(), "wcag_lo_settings.json")


def _load_settings():
    """Laad opgeslagen instellingen."""
    try:
        if os.path.exists(_SETTINGS_FILE):
            with open(_SETTINGS_FILE, "r") as f:
                settings = json.load(f)
                configure(
                    endpoint=settings.get("endpoint"),
                    timeout=settings.get("timeout"),
                )
    except Exception:
        pass


def _save_settings(endpoint, timeout):
    """Sla instellingen op."""
    try:
        with open(_SETTINGS_FILE, "w") as f:
            json.dump({"endpoint": endpoint, "timeout": timeout}, f)
    except Exception:
        pass


# ─── Hoofd UNO Component ────────────────────────────────────────────────

class WcagChecker(unohelper.Base, XJobExecutor):
    """
    Hoofd UNO component voor de WCAG Checker extensie.

    Ondersteunt de volgende commando's via trigger():
      - "check"      : Voer WCAG-controle uit
      - "clear"      : Wis alle WCAG-annotaties
      - "settings"   : Open instellingen dialoog
      - "connection" : Test NiFi-verbinding
    """

    def __init__(self, ctx):
        self.ctx = ctx
        self.smgr = ctx.ServiceManager
        _load_settings()

    def trigger(self, command):
        """Wordt aangeroepen vanuit menu/toolbar."""
        try:
            if command == "check":
                self._do_check()
            elif command == "clear":
                self._do_clear()
            elif command == "settings":
                self._do_settings()
            elif command == "connection":
                self._do_connection_test()
            else:
                self._show_message(
                    "Onbekend commando",
                    f"Commando '{command}' wordt niet herkend.",
                    "warning",
                )
        except Exception as e:
            self._show_message(
                "Fout",
                f"Er is een onverwachte fout opgetreden:\n\n{e}",
                "error",
            )

    # ─── Controle uitvoeren ──────────────────────────────────────────

    def _do_check(self):
        """Voer de volledige WCAG-controle uit."""
        doc = self._get_current_document()
        if not doc:
            return

        # Controleer of het een Writer-document is
        if not doc.supportsService("com.sun.star.text.TextDocument"):
            self._show_message(
                "Niet ondersteund",
                "WCAG-controle is alleen beschikbaar voor Writer-documenten (.odt/.docx).",
                "warning",
            )
            return

        # Stap 1: Sla document op als tijdelijk .docx
        self._show_status("Document voorbereiden...")

        temp_path = None
        try:
            temp_path = save_document_temp(doc, as_docx=True)

            # Stap 2: Stuur naar NiFi
            self._show_status("Document versturen naar WCAG-service...")
            report = check_document(temp_path)

            # Stap 3: Verwerk resultaten
            findings = report.get("findings", [])
            summary = report.get("summary", {})

            if not findings:
                self._show_message(
                    "WCAG Controle - Geen bevindingen",
                    "Het document voldoet aan de gecontroleerde WCAG 2.1 AA criteria.\n\n"
                    "Er zijn geen fouten of waarschuwingen gevonden.",
                    "info",
                )
                return

            # Stap 4: Annoteer het document
            self._show_status("Annotaties plaatsen...")
            annotation_count = annotate_document(doc, report)

            # Stap 5: Toon resultaat
            errors = summary.get("errors", 0)
            warnings = summary.get("warnings", 0)
            infos = summary.get("infos", 0)
            total = summary.get("totalFindings", 0)
            criteria = summary.get("wcagCriteriaAffected", 0)

            status_icon = "NIET VOLDAAN" if errors > 0 else "CONTROLE NODIG" if warnings > 0 else "VOLDOET"

            result_text = (
                f"Status: {status_icon}\n\n"
                f"Totaal: {total} bevindingen\n"
                f"  - Fouten: {errors}\n"
                f"  - Waarschuwingen: {warnings}\n"
                f"  - Informatie: {infos}\n\n"
                f"WCAG-criteria met bevindingen: {criteria}\n"
                f"Annotaties geplaatst: {annotation_count}\n\n"
                f"De bevindingen zijn als comments in het document geplaatst.\n"
                f"Gebruik Beeld > Opmerkingen om ze te bekijken."
            )

            msg_type = "error" if errors > 0 else "warning" if warnings > 0 else "info"
            self._show_message(
                "WCAG Controle - Resultaten",
                result_text,
                msg_type,
            )

        except NifiConnectionError as e:
            self._show_message(
                "Verbindingsfout",
                f"Kan geen verbinding maken met de WCAG-service:\n\n{e}\n\n"
                f"Controleer de instellingen via Extra > WCAG Instellingen.",
                "error",
            )
        except NifiCheckError as e:
            self._show_message(
                "Controlefout",
                f"Fout bij de WCAG-controle:\n\n{e}",
                "error",
            )
        finally:
            # Ruim tijdelijk bestand op
            if temp_path and os.path.exists(temp_path):
                try:
                    os.unlink(temp_path)
                except Exception:
                    pass

    # ─── Annotaties wissen ───────────────────────────────────────────

    def _do_clear(self):
        """Wis alle WCAG-annotaties uit het document."""
        doc = self._get_current_document()
        if not doc:
            return

        count = clear_annotations(doc)

        if count > 0:
            self._show_message(
                "Annotaties gewist",
                f"{count} WCAG-annotatie(s) verwijderd uit het document.",
                "info",
            )
        else:
            self._show_message(
                "Geen annotaties",
                "Er zijn geen WCAG-annotaties gevonden in dit document.",
                "info",
            )

    # ─── Instellingen ────────────────────────────────────────────────

    def _do_settings(self):
        """Toon het instellingen-dialoogvenster."""
        config = get_config()

        # Gebruik een eenvoudige input-dialoog
        # (UNO dialogen zijn complex; we gebruiken een simpele aanpak)
        toolkit = self.smgr.createInstanceWithContext(
            "com.sun.star.awt.Toolkit", self.ctx
        )

        # Vraag endpoint URL
        endpoint = self._input_dialog(
            "WCAG Instellingen",
            "NiFi Endpoint URL:",
            config["endpoint"],
        )

        if endpoint is None:  # Geannuleerd
            return

        # Vraag timeout
        timeout_str = self._input_dialog(
            "WCAG Instellingen",
            "Timeout (seconden):",
            str(config["timeout"]),
        )

        if timeout_str is None:
            return

        try:
            timeout = int(timeout_str)
        except ValueError:
            timeout = 60

        # Sla op en pas toe
        configure(endpoint=endpoint, timeout=timeout)
        _save_settings(endpoint, timeout)

        self._show_message(
            "Instellingen opgeslagen",
            f"Endpoint: {endpoint}\nTimeout: {timeout}s",
            "info",
        )

    # ─── Verbinding testen ───────────────────────────────────────────

    def _do_connection_test(self):
        """Test de verbinding met NiFi."""
        connected, message = check_connection()

        if connected:
            self._show_message(
                "Verbinding OK",
                f"Verbinding met de WCAG-service is geslaagd.\n\n{message}",
                "info",
            )
        else:
            self._show_message(
                "Geen verbinding",
                f"Kan geen verbinding maken met de WCAG-service.\n\n{message}\n\n"
                f"Controleer de instellingen via Extra > WCAG Instellingen.",
                "error",
            )

    # ─── Hulpfuncties ────────────────────────────────────────────────

    def _get_current_document(self):
        """Haal het huidige document op."""
        try:
            desktop = self.smgr.createInstanceWithContext(
                "com.sun.star.frame.Desktop", self.ctx
            )
            doc = desktop.getCurrentComponent()

            if doc is None:
                self._show_message(
                    "Geen document",
                    "Er is geen document geopend.",
                    "warning",
                )
                return None

            return doc
        except Exception as e:
            self._show_message(
                "Fout",
                f"Kan het huidige document niet ophalen:\n{e}",
                "error",
            )
            return None

    def _show_message(self, title, message, msg_type="info"):
        """Toon een berichtvenster."""
        try:
            desktop = self.smgr.createInstanceWithContext(
                "com.sun.star.frame.Desktop", self.ctx
            )
            frame = desktop.getCurrentFrame()
            if frame is None:
                return

            window = frame.getContainerWindow()
            toolkit = window.getToolkit()

            type_map = {
                "info": MessageBoxType.INFOBOX,
                "warning": MessageBoxType.WARNINGBOX,
                "error": MessageBoxType.ERRORBOX,
            }
            box_type = type_map.get(msg_type, MessageBoxType.INFOBOX)

            msgbox = toolkit.createMessageBox(
                window,
                box_type,
                MessageBoxButtons.BUTTONS_OK,
                title,
                message,
            )
            msgbox.execute()
        except Exception:
            # Fallback: print naar console
            print(f"[WCAG] {title}: {message}")

    def _show_status(self, message):
        """Toon een statusmelding in de statusbalk."""
        try:
            desktop = self.smgr.createInstanceWithContext(
                "com.sun.star.frame.Desktop", self.ctx
            )
            frame = desktop.getCurrentFrame()
            if frame:
                status_bar = frame.LayoutManager.getElement(
                    "private:resource/statusbar/statusbar"
                )
                if status_bar:
                    status_bar.setText(f"WCAG: {message}")
        except Exception:
            pass

    def _input_dialog(self, title, prompt, default=""):
        """
        Toon een simpele input-dialoog.
        Gebruikt de BASIC InputBox via DispatchHelper als workaround.
        """
        try:
            # Gebruik de ingebouwde BasicIDE InputBox via een omweg
            smgr = self.ctx.ServiceManager
            introspection = smgr.createInstanceWithContext(
                "com.sun.star.script.provider.ScriptProviderForBasic",
                self.ctx,
            )
            # Fallback: gebruik een simpele benadering
            # In LibreOffice is er geen directe Python InputBox,
            # dus we tonen een MessageBox met instructies
            self._show_message(
                title,
                f"{prompt}\n\nHuidige waarde: {default}\n\n"
                f"Om te wijzigen, bewerk het configuratiebestand:\n"
                f"{_SETTINGS_FILE}",
                "info",
            )
            return default  # Geef huidige waarde terug

        except Exception:
            return default


# ─── UNO Component Registratie ───────────────────────────────────────────

g_ImplementationHelper = unohelper.ImplementationHelper()
g_ImplementationHelper.addImplementation(
    WcagChecker,
    "nl.overheid.wcag.WcagChecker",
    ("com.sun.star.task.Job",),
)
