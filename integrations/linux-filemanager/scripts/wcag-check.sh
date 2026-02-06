#!/usr/bin/env bash
# ─────────────────────────────────────────────────────────────────────────────
# WCAG Toegankelijkheidscontrole — Kernscript
#
# Stuurt .docx bestanden naar de NiFi WCAG Checker backend en toont het
# resultaat via zenity (GTK), kdialog (KDE) of een terminal fallback.
#
# Gebruik:
#   wcag-check.sh [--save-report] [--gui=zenity|kdialog|auto] bestand1.docx [bestand2.docx ...]
#
# Configuratie:
#   ~/.config/wcag-checker/settings.conf
#
# Onderdeel van het WCAG-toegankelijkheidsproject voor de Nederlandse overheid.
# Licentie: EUPL-1.2
# ─────────────────────────────────────────────────────────────────────────────

set -euo pipefail

# ─── Standaard configuratie ──────────────────────────────────────────────────

WCAG_ENDPOINT="${WCAG_ENDPOINT:-https://localhost:8443/wcag/check}"
WCAG_TIMEOUT="${WCAG_TIMEOUT:-60}"
WCAG_SOURCE_APP="linux-filemanager"
CONFIG_DIR="${HOME}/.config/wcag-checker"
CONFIG_FILE="${CONFIG_DIR}/settings.conf"
SAVE_REPORT=false
GUI_MODE="auto"

# ─── Configuratie laden ──────────────────────────────────────────────────────

load_config() {
    if [[ -f "${CONFIG_FILE}" ]]; then
        # shellcheck source=/dev/null
        source "${CONFIG_FILE}"
    fi
}

save_config() {
    mkdir -p "${CONFIG_DIR}"
    cat > "${CONFIG_FILE}" << EOF
# WCAG Toegankelijkheidscontrole — Instellingen
# Gegenereerd op $(date -Iseconds)

# NiFi endpoint URL
WCAG_ENDPOINT="${WCAG_ENDPOINT}"

# Timeout in seconden
WCAG_TIMEOUT="${WCAG_TIMEOUT}"
EOF
}

# ─── GUI detectie ────────────────────────────────────────────────────────────

detect_gui() {
    if [[ "${GUI_MODE}" != "auto" ]]; then
        echo "${GUI_MODE}"
        return
    fi

    # Detecteer desktop-omgeving
    local de="${XDG_CURRENT_DESKTOP:-unknown}"

    if [[ "${de}" == *"KDE"* ]] && command -v kdialog &>/dev/null; then
        echo "kdialog"
    elif command -v zenity &>/dev/null; then
        echo "zenity"
    elif command -v kdialog &>/dev/null; then
        echo "kdialog"
    else
        echo "terminal"
    fi
}

# ─── Notificaties ────────────────────────────────────────────────────────────

notify_send() {
    local title="$1"
    local message="$2"
    local icon="${3:-dialog-information}"

    if command -v notify-send &>/dev/null; then
        notify-send --icon="${icon}" "${title}" "${message}" 2>/dev/null || true
    fi
}

# ─── GUI functies: Zenity (GTK/GNOME/Cinnamon/Xfce) ─────────────────────────

zenity_progress() {
    local title="$1"
    zenity --progress --title="${title}" --text="Verbinden met NiFi..." \
           --pulsate --auto-close --no-cancel --width=400 2>/dev/null
}

zenity_show_result() {
    local file="$1"
    local status="$2"
    local errors="$3"
    local warnings="$4"
    local infos="$5"
    local findings_text="$6"

    local filename
    filename=$(basename "${file}")

    local status_icon status_text
    case "${status}" in
        PASS)   status_icon="✅"; status_text="Geen problemen gevonden" ;;
        REVIEW) status_icon="⚠️"; status_text="Waarschuwingen gevonden" ;;
        FAIL)   status_icon="❌"; status_text="Fouten gevonden" ;;
        *)      status_icon="—";  status_text="Onbekend" ;;
    esac

    local summary="${status_icon} ${status_text}

Bestand: ${filename}

Fouten:            ${errors}
Waarschuwingen: ${warnings}
Informatief:       ${infos}

──────────────────────────────────
${findings_text}"

    local dialog_type="--info"
    [[ "${status}" == "FAIL" ]] && dialog_type="--warning"

    zenity ${dialog_type} \
        --title="WCAG Rapport — ${filename}" \
        --text="${summary}" \
        --width=550 --height=450 \
        --no-markup 2>/dev/null
}

zenity_show_multi_result() {
    local -n results_ref=$1
    local summary_text="$2"

    zenity --list \
        --title="WCAG Controle — Overzicht" \
        --text="${summary_text}" \
        --column="Status" --column="Bestand" --column="Fouten" \
        --column="Waarschuwingen" --column="Info" \
        --width=650 --height=400 \
        "${results_ref[@]}" 2>/dev/null
}

zenity_show_settings() {
    local result
    result=$(zenity --forms \
        --title="WCAG Instellingen" \
        --text="Configureer de NiFi-verbinding" \
        --add-entry="Endpoint URL" \
        --add-entry="Timeout (seconden)" \
        --separator="|" 2>/dev/null) || return

    local new_endpoint new_timeout
    new_endpoint=$(echo "${result}" | cut -d'|' -f1)
    new_timeout=$(echo "${result}" | cut -d'|' -f2)

    [[ -n "${new_endpoint}" ]] && WCAG_ENDPOINT="${new_endpoint}"
    [[ -n "${new_timeout}" ]] && WCAG_TIMEOUT="${new_timeout}"
    save_config
    notify_send "WCAG Instellingen" "Instellingen opgeslagen."
}

# ─── GUI functies: KDialog (KDE Plasma) ──────────────────────────────────────

kdialog_show_result() {
    local file="$1"
    local status="$2"
    local errors="$3"
    local warnings="$4"
    local infos="$5"
    local findings_text="$6"

    local filename
    filename=$(basename "${file}")

    local status_text
    case "${status}" in
        PASS)   status_text="Geen problemen gevonden" ;;
        REVIEW) status_text="Waarschuwingen gevonden" ;;
        FAIL)   status_text="Fouten gevonden" ;;
        *)      status_text="Onbekend" ;;
    esac

    local summary="${status_text}

Bestand: ${filename}
Fouten: ${errors} | Waarschuwingen: ${warnings} | Info: ${infos}

${findings_text}"

    local dialog_type="--msgbox"
    [[ "${status}" == "FAIL" ]] && dialog_type="--sorry"
    [[ "${status}" == "PASS" ]] && dialog_type="--msgbox"

    kdialog ${dialog_type} "${summary}" \
        --title "WCAG Rapport — ${filename}" 2>/dev/null
}

kdialog_show_settings() {
    local new_endpoint
    new_endpoint=$(kdialog --inputbox "NiFi Endpoint URL:" "${WCAG_ENDPOINT}" \
        --title "WCAG Instellingen" 2>/dev/null) || return

    local new_timeout
    new_timeout=$(kdialog --inputbox "Timeout (seconden):" "${WCAG_TIMEOUT}" \
        --title "WCAG Instellingen" 2>/dev/null) || return

    [[ -n "${new_endpoint}" ]] && WCAG_ENDPOINT="${new_endpoint}"
    [[ -n "${new_timeout}" ]] && WCAG_TIMEOUT="${new_timeout}"
    save_config
    notify_send "WCAG Instellingen" "Instellingen opgeslagen."
}

# ─── GUI functies: Terminal fallback ─────────────────────────────────────────

terminal_show_result() {
    local file="$1"
    local status="$2"
    local errors="$3"
    local warnings="$4"
    local infos="$5"
    local findings_text="$6"

    local filename
    filename=$(basename "${file}")

    echo ""
    echo "══════════════════════════════════════════════════════"
    echo "  WCAG Toegankelijkheidsrapport"
    echo "══════════════════════════════════════════════════════"
    echo "  Bestand:         ${filename}"
    echo "  Status:          ${status}"
    echo "  Fouten:          ${errors}"
    echo "  Waarschuwingen:  ${warnings}"
    echo "  Informatief:     ${infos}"
    echo "──────────────────────────────────────────────────────"
    echo ""
    echo "${findings_text}"
    echo ""
}

# ─── NiFi communicatie ───────────────────────────────────────────────────────

check_document() {
    local file="$1"
    local filename
    filename=$(basename "${file}")

    # POST naar NiFi als multipart/form-data
    local response http_code
    response=$(curl \
        --silent \
        --show-error \
        --insecure \
        --max-time "${WCAG_TIMEOUT}" \
        --write-out "\n%{http_code}" \
        --header "source.application: ${WCAG_SOURCE_APP}" \
        --header "source.document.id: ${filename}" \
        --form "file=@${file};type=application/vnd.openxmlformats-officedocument.wordprocessingml.document" \
        "${WCAG_ENDPOINT}" 2>&1) || {
            echo '{"error": "Kan geen verbinding maken met NiFi: '"${response}"'"}'
            return 1
        }

    # Splits response body en HTTP status code
    http_code=$(echo "${response}" | tail -n1)
    local body
    body=$(echo "${response}" | sed '$d')

    if [[ "${http_code}" -ne 200 ]]; then
        echo '{"error": "NiFi gaf statuscode '"${http_code}"': '"${body}"'"}'
        return 1
    fi

    echo "${body}"
}

# ─── JSON parsing (met jq als beschikbaar, anders fallback) ──────────────────

parse_report() {
    local json="$1"

    if command -v jq &>/dev/null; then
        parse_with_jq "${json}"
    else
        parse_with_grep "${json}"
    fi
}

parse_with_jq() {
    local json="$1"

    local errors warnings infos total status
    errors=$(echo "${json}" | jq -r '.summary.errors // 0')
    warnings=$(echo "${json}" | jq -r '.summary.warnings // 0')
    infos=$(echo "${json}" | jq -r '.summary.infos // 0')
    total=$(echo "${json}" | jq -r '.summary.totalFindings // 0')

    if [[ "${errors}" -gt 0 ]]; then
        status="FAIL"
    elif [[ "${warnings}" -gt 0 ]]; then
        status="REVIEW"
    else
        status="PASS"
    fi

    # Formatteer bevindingen als leesbare tekst
    local findings_text
    findings_text=$(echo "${json}" | jq -r '
        .findings[] |
        (if .severity == "ERROR" then "❌"
         elif .severity == "WARNING" then "⚠️"
         else "ℹ️" end) as $icon |
        "\($icon)  [\(.wcagCriterion)] \(.message)\n   ↳ \(.suggestion)\n"
    ' 2>/dev/null || echo "(Geen details beschikbaar)")

    echo "${status}|${errors}|${warnings}|${infos}|${findings_text}"
}

parse_with_grep() {
    # Simpele grep-fallback als jq niet beschikbaar is
    local json="$1"

    local errors warnings infos
    errors=$(echo "${json}" | grep -oP '"errors"\s*:\s*\K[0-9]+' | head -1 || echo "0")
    warnings=$(echo "${json}" | grep -oP '"warnings"\s*:\s*\K[0-9]+' | head -1 || echo "0")
    infos=$(echo "${json}" | grep -oP '"infos"\s*:\s*\K[0-9]+' | head -1 || echo "0")

    local status="PASS"
    [[ "${warnings}" -gt 0 ]] && status="REVIEW"
    [[ "${errors}" -gt 0 ]] && status="FAIL"

    echo "${status}|${errors}|${warnings}|${infos}|(Installeer jq voor gedetailleerde bevindingen)"
}

# ─── Rapport opslaan ─────────────────────────────────────────────────────────

save_json_report() {
    local file="$1"
    local json="$2"

    local dir name report_path
    dir=$(dirname "${file}")
    name=$(basename "${file}" .docx)
    report_path="${dir}/${name}.wcag-rapport.json"

    if command -v jq &>/dev/null; then
        echo "${json}" | jq '.' > "${report_path}"
    else
        echo "${json}" > "${report_path}"
    fi

    echo "${report_path}"
}

# ─── Verbinding testen ───────────────────────────────────────────────────────

test_connection() {
    local gui
    gui=$(detect_gui)

    local endpoint_host
    endpoint_host=$(echo "${WCAG_ENDPOINT}" | sed -E 's|https?://([^/]+).*|\1|')

    local result
    if curl --silent --insecure --max-time 10 \
            --output /dev/null --write-out "%{http_code}" \
            "${WCAG_ENDPOINT%/check}" &>/dev/null; then
        local message="NiFi bereikbaar op ${endpoint_host}"
        case "${gui}" in
            zenity)  zenity --info --title="WCAG Verbindingstest" --text="${message}" --width=350 2>/dev/null ;;
            kdialog) kdialog --msgbox "${message}" --title "WCAG Verbindingstest" 2>/dev/null ;;
            *)       echo "${message}" ;;
        esac
    else
        local message="Kan geen verbinding maken met ${endpoint_host}\n\nControleer of de NiFi-service draait."
        case "${gui}" in
            zenity)  zenity --warning --title="WCAG Verbindingstest" --text="${message}" --width=350 2>/dev/null ;;
            kdialog) kdialog --sorry "${message}" --title "WCAG Verbindingstest" 2>/dev/null ;;
            *)       echo "FOUT: ${message}" ;;
        esac
    fi
}

# ─── Hoofdlogica ─────────────────────────────────────────────────────────────

run_check() {
    local files=("$@")
    local gui
    gui=$(detect_gui)

    # Meervoudige resultaten voor batch-modus
    local -a multi_results=()
    local total_errors=0 total_warnings=0 fail_count=0

    for file in "${files[@]}"; do
        local filename
        filename=$(basename "${file}")

        # Controleer of bestand bestaat en .docx is
        if [[ ! -f "${file}" ]]; then
            notify_send "WCAG Fout" "Bestand niet gevonden: ${filename}" "dialog-error"
            continue
        fi

        if [[ "${file}" != *.docx ]]; then
            notify_send "WCAG Fout" "Geen .docx bestand: ${filename}" "dialog-error"
            continue
        fi

        notify_send "WCAG Controle" "Bezig met controleren: ${filename}" "document-send"

        # Verstuur naar NiFi
        local json
        if ! json=$(check_document "${file}"); then
            local error_msg
            error_msg=$(echo "${json}" | grep -oP '"error"\s*:\s*"\K[^"]+' || echo "Onbekende fout")

            case "${gui}" in
                zenity)  zenity --error --title="WCAG Fout" --text="Fout bij ${filename}:\n\n${error_msg}" --width=400 2>/dev/null ;;
                kdialog) kdialog --error "Fout bij ${filename}:\n\n${error_msg}" --title "WCAG Fout" 2>/dev/null ;;
                *)       echo "FOUT: ${error_msg}" ;;
            esac
            continue
        fi

        # Rapport opslaan indien gevraagd
        if [[ "${SAVE_REPORT}" == true ]]; then
            local report_path
            report_path=$(save_json_report "${file}" "${json}")
            notify_send "WCAG Rapport" "Opgeslagen: $(basename "${report_path}")"
        fi

        # Parse het rapport
        local parsed
        parsed=$(parse_report "${json}")

        local status errors warnings infos findings_text
        IFS='|' read -r status errors warnings infos findings_text <<< "${parsed}"

        # Toon resultaat
        if [[ ${#files[@]} -eq 1 ]]; then
            # Enkel bestand: toon gedetailleerd rapport
            case "${gui}" in
                zenity)  zenity_show_result "${file}" "${status}" "${errors}" "${warnings}" "${infos}" "${findings_text}" ;;
                kdialog) kdialog_show_result "${file}" "${status}" "${errors}" "${warnings}" "${infos}" "${findings_text}" ;;
                *)       terminal_show_result "${file}" "${status}" "${errors}" "${warnings}" "${infos}" "${findings_text}" ;;
            esac
        else
            # Meerdere bestanden: verzamel voor overzicht
            local status_icon
            case "${status}" in
                PASS)   status_icon="✅" ;;
                REVIEW) status_icon="⚠️" ;;
                FAIL)   status_icon="❌" ;;
                *)      status_icon="—" ;;
            esac

            multi_results+=("${status_icon}" "${filename}" "${errors}" "${warnings}" "${infos}")
            total_errors=$((total_errors + errors))
            total_warnings=$((total_warnings + warnings))
            [[ "${status}" == "FAIL" ]] && fail_count=$((fail_count + 1))
        fi
    done

    # Toon overzicht bij meerdere bestanden
    if [[ ${#files[@]} -gt 1 ]] && [[ ${#multi_results[@]} -gt 0 ]]; then
        local summary="${#files[@]} bestanden gecontroleerd — ${fail_count} met fouten — ${total_errors} fouten totaal — ${total_warnings} waarschuwingen totaal"

        case "${gui}" in
            zenity)  zenity_show_multi_result multi_results "${summary}" ;;
            kdialog) kdialog --msgbox "${summary}" --title "WCAG Overzicht" 2>/dev/null ;;
            *)       echo "${summary}" ;;
        esac
    fi
}

# ─── Argument parsing ────────────────────────────────────────────────────────

main() {
    load_config

    local files=()
    local action="check"

    while [[ $# -gt 0 ]]; do
        case "$1" in
            --save-report)   SAVE_REPORT=true; shift ;;
            --gui=*)         GUI_MODE="${1#--gui=}"; shift ;;
            --settings)      action="settings"; shift ;;
            --test)          action="test"; shift ;;
            --help|-h)
                echo "Gebruik: wcag-check.sh [opties] bestand1.docx [bestand2.docx ...]"
                echo ""
                echo "Opties:"
                echo "  --save-report    Sla het JSON-rapport op naast het document"
                echo "  --gui=TYPE       Forceer GUI: zenity, kdialog, terminal, auto"
                echo "  --settings       Open het instellingenvenster"
                echo "  --test           Test de NiFi-verbinding"
                echo "  --help           Toon deze hulp"
                echo ""
                echo "Configuratie: ${CONFIG_FILE}"
                exit 0
                ;;
            *)
                files+=("$1"); shift ;;
        esac
    done

    case "${action}" in
        settings)
            local gui; gui=$(detect_gui)
            case "${gui}" in
                zenity)  zenity_show_settings ;;
                kdialog) kdialog_show_settings ;;
                *)       echo "Bewerk handmatig: ${CONFIG_FILE}" ;;
            esac
            ;;
        test)
            test_connection
            ;;
        check)
            if [[ ${#files[@]} -eq 0 ]]; then
                echo "Fout: Geen bestanden opgegeven." >&2
                echo "Gebruik: wcag-check.sh bestand.docx" >&2
                exit 1
            fi
            run_check "${files[@]}"
            ;;
    esac
}

main "$@"
