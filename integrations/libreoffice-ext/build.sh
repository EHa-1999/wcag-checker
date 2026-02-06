#!/bin/bash
# ═══════════════════════════════════════════════════════════════════════
# Build script voor de WCAG Toegankelijkheidscontrole LibreOffice extensie
#
# Gebruik:
#   ./build.sh
#
# Output:
#   wcag-checker.oxt — Installeerbaar LibreOffice extensiebestand
# ═══════════════════════════════════════════════════════════════════════

set -e

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
OUTPUT_FILE="wcag-checker.oxt"

echo "╔══════════════════════════════════════════════════════╗"
echo "║  WCAG Toegankelijkheidscontrole — Build Extension   ║"
echo "╚══════════════════════════════════════════════════════╝"
echo ""

# Verwijder eventueel oud bestand
rm -f "$SCRIPT_DIR/$OUTPUT_FILE"

# Maak de .oxt (dit is gewoon een ZIP met specifieke structuur)
cd "$SCRIPT_DIR"
zip -r "$OUTPUT_FILE" \
    META-INF/ \
    python/ \
    pkg-description/ \
    Addons.xcu \
    description.xml \
    LICENSE \
    -x "*.pyc" "*__pycache__*" "*.DS_Store"

echo ""
echo "✅ Extensie gebouwd: $OUTPUT_FILE"
echo "   Grootte: $(du -h "$OUTPUT_FILE" | cut -f1)"
echo ""
echo "Installatie:"
echo "  1. Open LibreOffice Writer"
echo "  2. Ga naar Extra > Extensiebeheer..."
echo "  3. Klik 'Toevoegen...' en selecteer $OUTPUT_FILE"
echo "  4. Herstart LibreOffice"
echo ""
echo "Na installatie:"
echo "  - Menu:    Extra > WCAG Toegankelijkheid > Document controleren"
echo "  - Toolbar: WCAG Controle knop verschijnt automatisch"
