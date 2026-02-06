#!/usr/bin/env bash
# ─────────────────────────────────────────────────────────────────────────────
# WCAG Toegankelijkheidscontrole — Linux Bestandsbeheerder Installatie
#
# Detecteert de actieve desktop-omgeving en bestandsbeheerder(s) en
# installeert de juiste contextmenu-integratie.
#
# Gebruik:
#   ./install.sh              # Automatisch detecteren
#   ./install.sh --nemo       # Alleen Nemo
#   ./install.sh --nautilus   # Alleen GNOME Files
#   ./install.sh --dolphin    # Alleen Dolphin
#   ./install.sh --thunar     # Alleen Thunar
#   ./install.sh --all        # Alles installeren
#   ./install.sh --uninstall  # Verwijderen
#
# Onderdeel van het WCAG-toegankelijkheidsproject voor de Nederlandse overheid.
# Licentie: EUPL-1.2
# ─────────────────────────────────────────────────────────────────────────────

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
INSTALL_BIN="${HOME}/.local/bin"
INSTALL_PREFIX="${HOME}/.local/share"

# Kleuren
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
CYAN='\033[0;36m'
NC='\033[0m'  # Geen kleur

log_info()  { echo -e "${CYAN}[INFO]${NC}  $1"; }
log_ok()    { echo -e "${GREEN}[OK]${NC}    $1"; }
log_warn()  { echo -e "${YELLOW}[WARN]${NC}  $1"; }
log_error() { echo -e "${RED}[FOUT]${NC}  $1"; }

# ─── Detectie ────────────────────────────────────────────────────────────────

detect_file_managers() {
    local managers=()

    command -v nemo &>/dev/null && managers+=("nemo")
    command -v nautilus &>/dev/null && managers+=("nautilus")
    command -v dolphin &>/dev/null && managers+=("dolphin")
    command -v thunar &>/dev/null && managers+=("thunar")

    echo "${managers[@]}"
}

detect_desktop() {
    echo "${XDG_CURRENT_DESKTOP:-unknown}" | tr '[:upper:]' '[:lower:]'
}

# ─── Installatie: Kernscript ─────────────────────────────────────────────────

install_core_script() {
    log_info "Installeren van kernscript..."

    mkdir -p "${INSTALL_BIN}"
    cp "${SCRIPT_DIR}/scripts/wcag-check.sh" "${INSTALL_BIN}/wcag-check.sh"
    chmod +x "${INSTALL_BIN}/wcag-check.sh"

    # Controleer of ~/.local/bin in PATH zit
    if [[ ":${PATH}:" != *":${INSTALL_BIN}:"* ]]; then
        log_warn "${INSTALL_BIN} staat niet in je PATH."
        log_warn "Voeg toe aan ~/.bashrc of ~/.profile:"
        log_warn "  export PATH=\"\${HOME}/.local/bin:\${PATH}\""
    fi

    log_ok "Kernscript geïnstalleerd: ${INSTALL_BIN}/wcag-check.sh"
}

# ─── Installatie: Nemo (Linux Mint / Cinnamon) ───────────────────────────────

install_nemo() {
    local actions_dir="${INSTALL_PREFIX}/nemo/actions"
    local scripts_dir="${actions_dir}/action_scripts"

    log_info "Installeren voor Nemo..."

    mkdir -p "${actions_dir}" "${scripts_dir}"

    # Kopieer action-bestanden
    cp "${SCRIPT_DIR}/nemo/wcag-check.nemo_action" "${actions_dir}/"
    cp "${SCRIPT_DIR}/nemo/wcag-check-save.nemo_action" "${actions_dir}/"
    cp "${SCRIPT_DIR}/nemo/wcag-test.nemo_action" "${actions_dir}/"
    cp "${SCRIPT_DIR}/nemo/wcag-settings.nemo_action" "${actions_dir}/"

    # Maak een symlink in action_scripts zodat de Exec=<...> werkt
    ln -sf "${INSTALL_BIN}/wcag-check.sh" "${scripts_dir}/wcag-check.sh"

    log_ok "Nemo actions geïnstalleerd in ${actions_dir}"
    log_info "Beheer via: Nemo > Voorkeuren > Plugins"
}

# ─── Installatie: Nautilus / GNOME Files ─────────────────────────────────────

install_nautilus() {
    local ext_dir="${INSTALL_PREFIX}/nautilus-python/extensions"

    log_info "Installeren voor Nautilus (GNOME Files)..."

    # Controleer of nautilus-python beschikbaar is
    if ! python3 -c "from gi.repository import Nautilus" 2>/dev/null; then
        log_warn "nautilus-python (python3-nautilus) is niet geïnstalleerd."
        log_warn "Installeer met:"
        log_warn "  Ubuntu/Debian: sudo apt install python3-nautilus"
        log_warn "  Fedora:        sudo dnf install nautilus-python"
        log_warn "  Arch:          sudo pacman -S python-nautilus"
        log_warn ""
        log_warn "Extensie wordt toch gekopieerd — werkt na installatie van het pakket."
    fi

    mkdir -p "${ext_dir}"
    cp "${SCRIPT_DIR}/nautilus/wcag_nautilus_extension.py" "${ext_dir}/"

    log_ok "Nautilus extensie geïnstalleerd in ${ext_dir}"
    log_info "Herstart Nautilus: nautilus -q"
}

# ─── Installatie: Dolphin (KDE Plasma) ───────────────────────────────────────

install_dolphin() {
    local service_dir="${INSTALL_PREFIX}/kio/servicemenus"

    log_info "Installeren voor Dolphin (KDE Plasma)..."

    mkdir -p "${service_dir}"
    cp "${SCRIPT_DIR}/dolphin/wcag-check.desktop" "${service_dir}/"

    log_ok "Dolphin service menu geïnstalleerd in ${service_dir}"
    log_info "Beheer via: Dolphin > Instellingen > Services"
}

# ─── Installatie: Thunar (Xfce) ─────────────────────────────────────────────

install_thunar() {
    log_info "Installeren voor Thunar (Xfce)..."

    bash "${SCRIPT_DIR}/thunar/install-thunar-actions.sh"

    log_ok "Thunar actions geïnstalleerd"
    log_info "Beheer via: Thunar > Bewerken > Acties configureren"
}

# ─── Deïnstallatie ───────────────────────────────────────────────────────────

uninstall() {
    log_info "Verwijderen van WCAG-integratie..."

    # Kernscript
    rm -f "${INSTALL_BIN}/wcag-check.sh"
    log_ok "Kernscript verwijderd"

    # Nemo
    rm -f "${INSTALL_PREFIX}/nemo/actions/wcag-check.nemo_action"
    rm -f "${INSTALL_PREFIX}/nemo/actions/wcag-check-save.nemo_action"
    rm -f "${INSTALL_PREFIX}/nemo/actions/wcag-test.nemo_action"
    rm -f "${INSTALL_PREFIX}/nemo/actions/wcag-settings.nemo_action"
    rm -f "${INSTALL_PREFIX}/nemo/actions/action_scripts/wcag-check.sh"
    log_ok "Nemo actions verwijderd"

    # Nautilus
    rm -f "${INSTALL_PREFIX}/nautilus-python/extensions/wcag_nautilus_extension.py"
    log_ok "Nautilus extensie verwijderd"

    # Dolphin
    rm -f "${INSTALL_PREFIX}/kio/servicemenus/wcag-check.desktop"
    log_ok "Dolphin service menu verwijderd"

    # Thunar — gebruiker moet handmatig uca.xml bewerken
    if grep -q "wcag-check" "${HOME}/.config/Thunar/uca.xml" 2>/dev/null; then
        log_warn "Thunar: verwijder WCAG-acties handmatig uit:"
        log_warn "  ${HOME}/.config/Thunar/uca.xml"
    fi

    # Configuratie (optioneel)
    if [[ -d "${HOME}/.config/wcag-checker" ]]; then
        log_info "Configuratie gevonden in ~/.config/wcag-checker/"
        log_info "Verwijder handmatig als je deze niet meer nodig hebt."
    fi

    log_ok "Deïnstallatie voltooid"
}

# ─── Dependencies checken ────────────────────────────────────────────────────

check_dependencies() {
    local missing=()

    command -v curl &>/dev/null || missing+=("curl")
    command -v bash &>/dev/null || missing+=("bash")

    # Optioneel maar aanbevolen
    if ! command -v jq &>/dev/null; then
        log_warn "jq is niet geïnstalleerd — bevindingen worden beperkt weergegeven."
        log_warn "Installeer met: sudo apt install jq (of dnf/pacman equivalent)"
    fi

    if ! command -v zenity &>/dev/null && ! command -v kdialog &>/dev/null; then
        log_warn "Geen GUI-dialoog tool gevonden (zenity of kdialog)."
        log_warn "Resultaten worden in de terminal getoond."
    fi

    if [[ ${#missing[@]} -gt 0 ]]; then
        log_error "Ontbrekende verplichte dependencies: ${missing[*]}"
        log_error "Installeer deze eerst."
        exit 1
    fi
}

# ─── Hoofdprogramma ──────────────────────────────────────────────────────────

main() {
    echo ""
    echo -e "${CYAN}╔══════════════════════════════════════════════════════════╗${NC}"
    echo -e "${CYAN}║  WCAG Toegankelijkheidscontrole                        ║${NC}"
    echo -e "${CYAN}║  Linux Bestandsbeheerder Integratie                    ║${NC}"
    echo -e "${CYAN}╚══════════════════════════════════════════════════════════╝${NC}"
    echo ""

    # Argument parsing
    local targets=()

    if [[ $# -eq 0 ]]; then
        # Auto-detectie
        read -ra targets <<< "$(detect_file_managers)"
        if [[ ${#targets[@]} -eq 0 ]]; then
            log_error "Geen ondersteunde bestandsbeheerder gevonden."
            log_error "Ondersteund: Nemo, Nautilus, Dolphin, Thunar"
            exit 1
        fi
        log_info "Gedetecteerde bestandsbeheerder(s): ${targets[*]}"
    else
        case "$1" in
            --nemo)      targets=("nemo") ;;
            --nautilus)  targets=("nautilus") ;;
            --dolphin)   targets=("dolphin") ;;
            --thunar)    targets=("thunar") ;;
            --all)       targets=("nemo" "nautilus" "dolphin" "thunar") ;;
            --uninstall) uninstall; exit 0 ;;
            --help|-h)
                echo "Gebruik: $0 [optie]"
                echo ""
                echo "Opties:"
                echo "  (geen)         Automatisch detecteren"
                echo "  --nemo         Alleen Nemo (Linux Mint/Cinnamon)"
                echo "  --nautilus     Alleen GNOME Files (Nautilus)"
                echo "  --dolphin      Alleen Dolphin (KDE Plasma)"
                echo "  --thunar       Alleen Thunar (Xfce)"
                echo "  --all          Alles installeren"
                echo "  --uninstall    Verwijderen"
                echo "  --help         Deze hulp"
                exit 0
                ;;
            *)
                log_error "Onbekende optie: $1"
                log_error "Gebruik: $0 --help"
                exit 1
                ;;
        esac
    fi

    echo ""
    check_dependencies
    echo ""

    # Installeer kernscript (altijd)
    install_core_script
    echo ""

    # Installeer per bestandsbeheerder
    for target in "${targets[@]}"; do
        case "${target}" in
            nemo)     install_nemo ;;
            nautilus) install_nautilus ;;
            dolphin)  install_dolphin ;;
            thunar)   install_thunar ;;
        esac
        echo ""
    done

    echo -e "${GREEN}══════════════════════════════════════════════════════════${NC}"
    echo -e "${GREEN}  Installatie voltooid!${NC}"
    echo ""
    echo "  Herstart je bestandsbeheerder om de wijzigingen te zien."
    echo "  Klik daarna rechts op een .docx bestand voor de WCAG-opties."
    echo ""
    echo "  Configuratie: ~/.config/wcag-checker/settings.conf"
    echo "  Deïnstalleren: $0 --uninstall"
    echo ""
}

main "$@"
