#!/usr/bin/env bash
# ─────────────────────────────────────────────────────────────────────────────
# WCAG Toegankelijkheidscontrole — Thunar (Xfce) Custom Actions Installer
#
# Thunar slaat custom actions op in ~/.config/Thunar/uca.xml.
# Dit script voegt de WCAG-acties toe aan dat bestand.
#
# Gebruik: ./install-thunar-actions.sh
# ─────────────────────────────────────────────────────────────────────────────

set -euo pipefail

UCA_FILE="${HOME}/.config/Thunar/uca.xml"

# Maak backup
if [[ -f "${UCA_FILE}" ]]; then
    cp "${UCA_FILE}" "${UCA_FILE}.bak.$(date +%Y%m%d)"
fi

# Maak de directory aan als die niet bestaat
mkdir -p "$(dirname "${UCA_FILE}")"

# Controleer of het bestand al WCAG-acties bevat
if grep -q "WCAG Controleren" "${UCA_FILE}" 2>/dev/null; then
    echo "WCAG-acties zijn al geïnstalleerd in Thunar."
    echo "Verwijder ze handmatig uit ${UCA_FILE} om opnieuw te installeren."
    exit 0
fi

# Als het bestand niet bestaat, maak een nieuw aan
if [[ ! -f "${UCA_FILE}" ]]; then
    cat > "${UCA_FILE}" << 'XMLEOF'
<?xml version="1.0" encoding="UTF-8"?>
<actions>
</actions>
XMLEOF
fi

# Voeg de WCAG-acties toe vóór de afsluitende </actions> tag
sed -i '/<\/actions>/i\
    <action>\
        <icon>document-properties</icon>\
        <name>WCAG Controleren</name>\
        <submenu>WCAG Toegankelijkheid</submenu>\
        <unique-id>wcag-check-001</unique-id>\
        <command>wcag-check.sh --gui=zenity %F</command>\
        <description>Controleer document op WCAG 2.1 AA toegankelijkheid</description>\
        <range>*</range>\
        <patterns>*.docx</patterns>\
        <other-files/>\
    </action>\
    <action>\
        <icon>document-save</icon>\
        <name>WCAG Controleren + Rapport opslaan</name>\
        <submenu>WCAG Toegankelijkheid</submenu>\
        <unique-id>wcag-check-002</unique-id>\
        <command>wcag-check.sh --gui=zenity --save-report %F</command>\
        <description>Controleer en sla het JSON-rapport op</description>\
        <range>*</range>\
        <patterns>*.docx</patterns>\
        <other-files/>\
    </action>\
    <action>\
        <icon>network-transmit-receive</icon>\
        <name>WCAG Verbinding testen</name>\
        <submenu>WCAG Toegankelijkheid</submenu>\
        <unique-id>wcag-check-003</unique-id>\
        <command>wcag-check.sh --gui=zenity --test</command>\
        <description>Test of de NiFi-service bereikbaar is</description>\
        <range></range>\
        <patterns>*</patterns>\
        <directories/>\
        <other-files/>\
    </action>\
    <action>\
        <icon>preferences-system</icon>\
        <name>WCAG Instellingen...</name>\
        <submenu>WCAG Toegankelijkheid</submenu>\
        <unique-id>wcag-check-004</unique-id>\
        <command>wcag-check.sh --gui=zenity --settings</command>\
        <description>Configureer het NiFi-endpoint</description>\
        <range></range>\
        <patterns>*</patterns>\
        <directories/>\
        <other-files/>\
    </action>' "${UCA_FILE}"

echo "WCAG-acties toegevoegd aan Thunar."
echo "Herstart Thunar om de wijzigingen te zien:"
echo "  thunar -q && thunar &"
