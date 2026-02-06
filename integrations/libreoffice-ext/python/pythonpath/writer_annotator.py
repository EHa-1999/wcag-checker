# -*- coding: utf-8 -*-
"""
Writer Annotator
~~~~~~~~~~~~~~~~

Plaatst WCAG-bevindingen als annotaties (comments) in een LibreOffice Writer
document via de UNO API.

Gebruikt com.sun.star.text.textfield.Annotation voor het aanmaken van
comments die gekoppeld worden aan specifieke paragrafen.

Licentie: EUPL-1.2
"""

import uno
from datetime import datetime

# ─── Constanten ──────────────────────────────────────────────────────────

AUTHOR = "WCAG Toegankelijkheidscontrole"

SEVERITY_PREFIX = {
    "ERROR": "\u274C FOUT",       # ❌
    "WARNING": "\u26A0 WAARSCH.", # ⚠
    "INFO": "\u2139 INFO",        # ℹ
}

SEVERITY_LABEL = {
    "ERROR": "Fout",
    "WARNING": "Waarschuwing",
    "INFO": "Informatie",
}


# ─── Hoofd functie ──────────────────────────────────────────────────────

def annotate_document(doc, report):
    """
    Plaats alle WCAG-bevindingen als annotaties in het document.

    Args:
        doc: Het UNO Writer document object (XTextDocument)
        report: Het JSON-rapport als dict van de NiFi checker

    Returns:
        int: Aantal geplaatste annotaties
    """
    findings = report.get("findings", [])
    if not findings:
        return 0

    text = doc.getText()
    paragraphs = _get_paragraphs(text)

    count = 0

    # Stap 1: Samenvattingsannotatie op eerste paragraaf
    if paragraphs and findings:
        summary_text = _build_summary(report)
        _insert_annotation(doc, text, paragraphs[0], summary_text)
        count += 1

    # Stap 2: Groepeer bevindingen per paragraaf
    grouped = _group_by_paragraph(findings)

    for para_idx, para_findings in grouped.items():
        if 0 <= para_idx < len(paragraphs):
            paragraph = paragraphs[para_idx]
            comment_text = _build_findings_comment(para_findings)
            _insert_annotation(doc, text, paragraph, comment_text)
            count += 1

    return count


def clear_annotations(doc):
    """
    Verwijder alle WCAG-annotaties uit het document.

    Zoekt annotaties van auteur "WCAG Toegankelijkheidscontrole"
    en verwijdert deze.

    Args:
        doc: Het UNO Writer document object

    Returns:
        int: Aantal verwijderde annotaties
    """
    text = doc.getText()
    text_fields = doc.getTextFields()
    enum = text_fields.createEnumeration()

    to_remove = []
    while enum.hasMoreElements():
        field = enum.nextElement()
        # Check of het een Annotation is
        if field.supportsService("com.sun.star.text.textfield.Annotation"):
            author = field.getPropertyValue("Author")
            if author == AUTHOR:
                to_remove.append(field)

    for field in to_remove:
        text.removeTextContent(field)

    return len(to_remove)


# ─── Annotatie aanmaken ─────────────────────────────────────────────────

def _insert_annotation(doc, text, paragraph, content):
    """
    Maak een annotatie (comment) aan op een specifieke paragraaf.

    Gebruikt com.sun.star.text.textfield.Annotation service.
    """
    annotation = doc.createInstance("com.sun.star.text.textfield.Annotation")

    # Stel eigenschappen in
    annotation.setPropertyValue("Author", AUTHOR)
    annotation.setPropertyValue("Content", content)

    # Datum instellen
    now = datetime.now()
    dt = uno.createUnoStruct("com.sun.star.util.DateTime")
    dt.Year = now.year
    dt.Month = now.month
    dt.Day = now.day
    dt.Hours = now.hour
    dt.Minutes = now.minute
    dt.Seconds = now.second
    annotation.setPropertyValue("DateTimeValue", dt)

    # Voeg toe aan het begin van de paragraaf
    para_text = paragraph.getText()
    para_start = paragraph.getStart()

    try:
        text.insertTextContent(para_start, annotation, False)
    except Exception:
        # Fallback: probeer via de paragraaf-tekst zelf
        try:
            para_text.insertTextContent(para_start, annotation, False)
        except Exception:
            pass  # Sommige paragrafen ondersteunen geen annotaties


# ─── Paragrafen ophalen ──────────────────────────────────────────────────

def _get_paragraphs(text):
    """
    Haal alle paragrafen op uit de tekst via XEnumerationAccess.

    Returns:
        list: Lijst van paragraaf-objecten
    """
    paragraphs = []
    enum = text.createEnumeration()

    while enum.hasMoreElements():
        element = enum.nextElement()
        # Alleen echte paragrafen (geen tabellen etc.)
        if element.supportsService("com.sun.star.text.Paragraph"):
            paragraphs.append(element)

    return paragraphs


# ─── Bevindingen groeperen ───────────────────────────────────────────────

def _group_by_paragraph(findings):
    """
    Groepeer bevindingen per paragraphIndex.

    Returns:
        dict: {paragraphIndex: [findings]}
    """
    grouped = {}
    for finding in findings:
        location = finding.get("location", {})
        idx = location.get("paragraphIndex")
        if idx is None:
            idx = location.get("bodyElementIndex")
        if idx is None:
            continue

        idx = int(idx)
        if idx not in grouped:
            grouped[idx] = []
        grouped[idx].append(finding)

    return grouped


# ─── Tekst formattering ─────────────────────────────────────────────────

def _build_summary(report):
    """Bouw de samenvattingstekst voor de eerste annotatie."""
    summary = report.get("summary", {})
    errors = summary.get("errors", 0)
    warnings = summary.get("warnings", 0)
    infos = summary.get("infos", 0)
    total = summary.get("totalFindings", 0)
    criteria = summary.get("wcagCriteriaAffected", 0)

    lines = [
        "=== WCAG Toegankelijkheidscontrole ===",
        "",
        f"Totaal: {total} bevindingen",
        f"  Fouten: {errors}",
        f"  Waarschuwingen: {warnings}",
        f"  Informatie: {infos}",
        "",
        f"WCAG-criteria met bevindingen: {criteria}",
        "",
        "Bekijk de individuele comments voor details",
        "per bevinding met locatie en aanbeveling.",
    ]

    return "\n".join(lines)


def _build_findings_comment(findings):
    """Bouw een comment-tekst voor één of meerdere bevindingen."""
    if len(findings) == 1:
        return _format_finding(findings[0])

    lines = [f"{len(findings)} WCAG-bevindingen op deze locatie:", ""]

    for i, finding in enumerate(findings):
        lines.append(f"-- {i + 1}/{len(findings)} --")
        lines.append(_format_finding(finding))
        if i < len(findings) - 1:
            lines.append("")

    return "\n".join(lines)


def _format_finding(finding):
    """Formatteer één bevinding als leesbare tekst."""
    severity = finding.get("severity", "INFO")
    label = SEVERITY_LABEL.get(severity, severity)
    criterion = finding.get("wcagCriterion", "?")
    level = finding.get("wcagLevel", "?")
    message = finding.get("message", "")
    suggestion = finding.get("suggestion", "")
    check_id = finding.get("checkId", "")

    lines = [
        f"{label} - WCAG {criterion} (niveau {level})",
        "",
        message,
        "",
        f"Aanbeveling: {suggestion}",
        "",
        f"[{check_id}]",
    ]

    return "\n".join(lines)


# ─── Navigatie ───────────────────────────────────────────────────────────

def navigate_to_paragraph(doc, paragraph_index):
    """
    Navigeer naar en selecteer een specifieke paragraaf in het document.

    Args:
        doc: Het UNO Writer document object
        paragraph_index: Index van de paragraaf
    """
    text = doc.getText()
    paragraphs = _get_paragraphs(text)

    if 0 <= paragraph_index < len(paragraphs):
        paragraph = paragraphs[paragraph_index]
        controller = doc.getCurrentController()
        view_cursor = controller.getViewCursor()
        view_cursor.gotoStart(False)

        # Ga naar de paragraaf via een tekst-cursor
        text_cursor = text.createTextCursorByRange(paragraph.getStart())
        text_cursor.gotoStartOfParagraph(False)
        text_cursor.gotoEndOfParagraph(True)  # Selecteer hele paragraaf

        # Stel de view-cursor in
        view_cursor.gotoStart(False)
        controller.select(text_cursor)
