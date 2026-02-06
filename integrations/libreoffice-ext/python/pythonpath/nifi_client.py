# -*- coding: utf-8 -*-
"""
NiFi WCAG Checker Client
~~~~~~~~~~~~~~~~~~~~~~~~~

HTTP client voor communicatie met de Apache NiFi WCAG Checker backend.
Stuurt .odt/.docx documenten en ontvangt een JSON-rapport terug.

Deel van de WCAG Toegankelijkheidscontrole LibreOffice extensie.
Licentie: EUPL-1.2
"""

import json
import os
import tempfile
from urllib.request import Request, urlopen
from urllib.error import URLError, HTTPError
from urllib.parse import urlparse
import uuid
import mimetypes

# ─── Configuratie ───────────────────────────────────────────────────────

DEFAULT_ENDPOINT = "https://localhost:8443/wcag/check"
DEFAULT_TIMEOUT = 60  # seconden
SOURCE_APPLICATION = "libreoffice"

_config = {
    "endpoint": DEFAULT_ENDPOINT,
    "timeout": DEFAULT_TIMEOUT,
}


def configure(endpoint=None, timeout=None):
    """Configureer het NiFi endpoint."""
    if endpoint:
        _config["endpoint"] = endpoint
    if timeout:
        _config["timeout"] = timeout


def get_config():
    """Geef de huidige configuratie terug."""
    return dict(_config)


# ─── Multipart Form Data ───────────────────────────────────────────────

def _encode_multipart(file_path, boundary):
    """
    Encodeer een bestand als multipart/form-data.
    Gebruikt geen externe libraries (werkt met LibreOffice's ingebouwde Python).
    """
    filename = os.path.basename(file_path)
    mime_type = mimetypes.guess_type(filename)[0] or "application/octet-stream"

    lines = []
    lines.append(f"--{boundary}".encode())
    lines.append(
        f'Content-Disposition: form-data; name="file"; filename="{filename}"'.encode()
    )
    lines.append(f"Content-Type: {mime_type}".encode())
    lines.append(b"")

    with open(file_path, "rb") as f:
        file_data = f.read()

    lines.append(file_data)
    lines.append(f"--{boundary}--".encode())
    lines.append(b"")

    # Join met CRLF
    body = b"\r\n".join(lines)
    return body


# ─── API Client ─────────────────────────────────────────────────────────

def check_document(file_path, document_id=None):
    """
    Stuur een document naar NiFi voor WCAG-controle.

    Args:
        file_path: Pad naar het (tijdelijke) .odt of .docx bestand
        document_id: Optionele document-ID voor tracking

    Returns:
        dict: Het JSON-rapport van de NiFi processor

    Raises:
        NifiConnectionError: Bij verbindingsproblemen
        NifiCheckError: Bij fouten in de WCAG-controle
    """
    if not os.path.exists(file_path):
        raise NifiCheckError(f"Bestand niet gevonden: {file_path}")

    boundary = f"----WcagCheck{uuid.uuid4().hex[:16]}"
    body = _encode_multipart(file_path, boundary)

    # Headers conform de NiFi ListenHTTP verwachting
    headers = {
        "Content-Type": f"multipart/form-data; boundary={boundary}",
        "source.application": SOURCE_APPLICATION,
    }

    if document_id:
        headers["source.document.id"] = document_id

    try:
        req = Request(
            _config["endpoint"],
            data=body,
            headers=headers,
            method="POST",
        )

        response = urlopen(req, timeout=_config["timeout"])
        response_data = response.read()
        content_type = response.headers.get("Content-Type", "")

        # Check of het een JSON-rapport is
        if "json" in content_type or response_data.startswith(b"{"):
            report = json.loads(response_data.decode("utf-8"))
            return report

        # Als het een geannoteerd document is (voor toekomstig gebruik)
        # Probeer rapport uit header te halen
        report_header = response.headers.get("X-Wcag-Report", "")
        if report_header:
            import base64
            report = json.loads(base64.b64decode(report_header).decode("utf-8"))
            return report

        # Fallback: probeer als JSON te parsen
        try:
            return json.loads(response_data.decode("utf-8"))
        except (json.JSONDecodeError, UnicodeDecodeError):
            raise NifiCheckError(
                "Onverwacht antwoord van NiFi: geen JSON-rapport ontvangen."
            )

    except HTTPError as e:
        error_body = e.read().decode("utf-8", errors="replace")
        raise NifiCheckError(
            f"NiFi gaf foutcode {e.code}: {error_body[:200]}"
        )
    except URLError as e:
        raise NifiConnectionError(
            f"Kan geen verbinding maken met NiFi ({_config['endpoint']}): {e.reason}"
        )
    except Exception as e:
        if "timed out" in str(e).lower() or "timeout" in str(e).lower():
            raise NifiConnectionError(
                f"Timeout: NiFi reageerde niet binnen {_config['timeout']} seconden."
            )
        raise NifiCheckError(f"Onverwachte fout: {e}")


def check_connection():
    """
    Test de verbinding met het NiFi endpoint.

    Returns:
        tuple: (is_connected: bool, message: str)
    """
    try:
        parsed = urlparse(_config["endpoint"])
        test_url = f"{parsed.scheme}://{parsed.netloc}"

        req = Request(test_url, method="HEAD")
        urlopen(req, timeout=5)
        return True, f"Verbonden met {parsed.hostname}"
    except Exception as e:
        return False, f"Geen verbinding: {e}"


# ─── Hulpfunctie: document opslaan als tijdelijk bestand ────────────────

def save_document_temp(doc, as_docx=True):
    """
    Sla een LibreOffice document op als tijdelijk bestand.

    Args:
        doc: Het UNO document object
        as_docx: True voor .docx formaat, False voor .odt

    Returns:
        str: Pad naar het tijdelijke bestand
    """
    import uno
    from com.sun.star.beans import PropertyValue

    if as_docx:
        suffix = ".docx"
        filter_name = "MS Word 2007 XML"
    else:
        suffix = ".odt"
        filter_name = "writer8"

    # Maak tijdelijk bestand
    fd, temp_path = tempfile.mkstemp(suffix=suffix, prefix="wcag_check_")
    os.close(fd)

    # Converteer pad naar file URL
    file_url = uno.systemPathToFileUrl(temp_path)

    # Sla op met het juiste filter
    props = []
    prop = PropertyValue()
    prop.Name = "FilterName"
    prop.Value = filter_name
    props.append(prop)

    prop2 = PropertyValue()
    prop2.Name = "Overwrite"
    prop2.Value = True
    props.append(prop2)

    doc.storeToURL(file_url, tuple(props))

    return temp_path


# ─── Custom Exceptions ──────────────────────────────────────────────────

class NifiConnectionError(Exception):
    """Fout bij verbinding met NiFi."""
    pass


class NifiCheckError(Exception):
    """Fout bij het uitvoeren van de WCAG-controle."""
    pass
