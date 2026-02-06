/**
 * WCAG Toegankelijkheidscontrole — Taskpane Logic
 *
 * Orkestreert de UI van het taskpane:
 *   - Document controleren via NiFi backend
 *   - Bevindingen tonen in een interactieve lijst
 *   - Navigatie naar bevindingen in het document
 *   - Instellingen beheren (endpoint, timeout)
 */

import {
    configure,
    getConfig,
    WcagFinding,
    WcagReport,
    CheckResult,
    WcagStatus,
} from "../services/nifiClient";
import {
    performCheck,
    navigateToFinding,
    clearAnnotations,
    CheckProgress,
} from "../services/wordHandler";

// ─── State ──────────────────────────────────────────────────────────────

let lastResult: CheckResult | null = null;
let activeFilter: string = "all";

// ─── DOM Referenties ────────────────────────────────────────────────────

const $ = (id: string) => document.getElementById(id)!;

// ─── Initialisatie ──────────────────────────────────────────────────────

Office.onReady((info) => {
    if (info.host === Office.HostType.Word) {
        initializeUI();
        loadSettings();
        checkConnection();
    }
});

function initializeUI(): void {
    // Hoofdknoppen
    $("btn-check").addEventListener("click", handleCheck);
    $("btn-clear").addEventListener("click", handleClear);
    $("btn-recheck").addEventListener("click", handleCheck);
    $("btn-retry").addEventListener("click", handleCheck);

    // Instellingen
    $("btn-settings").addEventListener("click", toggleSettings);
    $("btn-save-settings").addEventListener("click", saveSettings);
    $("btn-cancel-settings").addEventListener("click", toggleSettings);

    // Filter-knoppen
    document.querySelectorAll(".filter-btn").forEach((btn) => {
        btn.addEventListener("click", (e) => {
            const filter = (e.target as HTMLElement).dataset.filter || "all";
            setFilter(filter);
        });
    });
}

// ─── Instellingen ───────────────────────────────────────────────────────

function loadSettings(): void {
    // Laad uit localStorage (persistent tussen sessies)
    const saved = localStorage.getItem("wcag-addin-settings");
    if (saved) {
        try {
            const settings = JSON.parse(saved);
            configure(settings);
            (document.getElementById("input-endpoint") as HTMLInputElement).value =
                settings.nifiEndpoint || getConfig().nifiEndpoint;
            (document.getElementById("input-timeout") as HTMLInputElement).value =
                String((settings.timeout || getConfig().timeout) / 1000);
        } catch {
            // Gebruik defaults
        }
    }
}

function saveSettings(): void {
    const endpoint = (document.getElementById("input-endpoint") as HTMLInputElement).value.trim();
    const timeoutSec = parseInt(
        (document.getElementById("input-timeout") as HTMLInputElement).value, 10
    );

    if (!endpoint) {
        alert("Vul een geldig NiFi endpoint in.");
        return;
    }

    const settings = {
        nifiEndpoint: endpoint,
        timeout: (timeoutSec || 60) * 1000,
    };

    configure(settings);
    localStorage.setItem("wcag-addin-settings", JSON.stringify(settings));
    toggleSettings();
    checkConnection();
}

function toggleSettings(): void {
    const panel = $("settings-panel");
    panel.hidden = !panel.hidden;
}

// ─── Verbinding controleren ─────────────────────────────────────────────

async function checkConnection(): Promise<void> {
    const banner = $("connection-banner");
    const icon = $("connection-icon");
    const text = $("connection-text");
    const config = getConfig();

    banner.className = "connection-banner connection-banner--unknown";
    text.textContent = "Verbinding controleren...";

    try {
        // Doe een simpele HEAD/OPTIONS request naar het endpoint
        const controller = new AbortController();
        const timeoutId = setTimeout(() => controller.abort(), 5000);

        const response = await fetch(config.nifiEndpoint, {
            method: "OPTIONS",
            signal: controller.signal,
        });

        clearTimeout(timeoutId);

        banner.className = "connection-banner connection-banner--ok";
        text.textContent = `Verbonden met ${new URL(config.nifiEndpoint).hostname}`;
    } catch {
        banner.className = "connection-banner connection-banner--error";
        text.textContent = "Geen verbinding met NiFi-service";
    }
}

// ─── Document controleren ───────────────────────────────────────────────

async function handleCheck(): Promise<void> {
    // UI: toon voortgang, verberg rest
    showSection("progress");
    $("btn-check").setAttribute("disabled", "true");

    try {
        lastResult = await performCheck(updateProgress);
        showResults(lastResult);
    } catch (error) {
        showError((error as Error).message);
    } finally {
        $("btn-check").removeAttribute("disabled");
    }
}

function updateProgress(progress: CheckProgress): void {
    const fill = $("progress-fill") as HTMLElement;
    const text = $("progress-text");

    fill.style.width = `${progress.percent}%`;
    text.textContent = progress.message;
}

// ─── Resultaten tonen ───────────────────────────────────────────────────

function showResults(result: CheckResult): void {
    const report = result.report;

    // Status badge
    updateStatusBadge(result.status);

    // Samenvatting cijfers
    $("count-errors").textContent = String(report.summary.errors);
    $("count-warnings").textContent = String(report.summary.warnings);
    $("count-infos").textContent = String(report.summary.infos);

    // Bevindingen renderen
    renderFindings(report.findings);

    // Knoppen activeren
    ($("btn-clear") as HTMLButtonElement).disabled = false;
    ($("btn-recheck") as HTMLButtonElement).disabled = false;

    // Secties tonen
    showSection("results");
}

function updateStatusBadge(status: WcagStatus): void {
    const badge = $("status-badge");
    const icon = $("status-icon");
    const text = $("status-text");

    badge.className = `status-badge status-badge--${status.toLowerCase()}`;

    switch (status) {
        case "PASS":
            icon.textContent = "✅";
            text.textContent = "Document voldoet aan WCAG 2.1 AA";
            break;
        case "REVIEW":
            icon.textContent = "⚠️";
            text.textContent = "Handmatige controle aanbevolen";
            break;
        case "FAIL":
            icon.textContent = "❌";
            text.textContent = "Toegankelijkheidsproblemen gevonden";
            break;
    }
}

// ─── Bevindingen renderen ───────────────────────────────────────────────

function renderFindings(findings: WcagFinding[]): void {
    const list = $("findings-list");
    list.innerHTML = "";

    const filtered = activeFilter === "all"
        ? findings
        : findings.filter((f) => f.severity === activeFilter);

    if (filtered.length === 0) {
        list.innerHTML = `
            <div class="empty-state" style="padding: 16px 0;">
                <p class="empty-state__text">Geen bevindingen voor dit filter.</p>
            </div>
        `;
        return;
    }

    // Sorteer: errors eerst, dan warnings, dan info
    const severityOrder: Record<string, number> = { ERROR: 0, WARNING: 1, INFO: 2 };
    const sorted = [...filtered].sort(
        (a, b) => (severityOrder[a.severity] ?? 3) - (severityOrder[b.severity] ?? 3)
    );

    for (const finding of sorted) {
        const card = createFindingCard(finding);
        list.appendChild(card);
    }
}

function createFindingCard(finding: WcagFinding): HTMLElement {
    const card = document.createElement("div");
    card.className = `finding-card finding-card--${finding.severity}`;
    card.setAttribute("role", "listitem");
    card.setAttribute("tabindex", "0");
    card.setAttribute("aria-label",
        `${finding.severity}: ${finding.message} — WCAG ${finding.wcagCriterion}`);

    const severityEmoji: Record<string, string> = {
        ERROR: "🔴",
        WARNING: "🟡",
        INFO: "🔵",
    };

    const locationText = finding.location.textSnippet
        ? `"${truncate(finding.location.textSnippet, 40)}"`
        : `Element ${finding.location.bodyElementIndex ?? "?"}`;

    card.innerHTML = `
        <div class="finding-card__header">
            <span class="finding-card__severity">${severityEmoji[finding.severity] || "⚪"}</span>
            <span class="finding-card__message">${escapeHtml(finding.message)}</span>
            <span class="finding-card__criterion">WCAG ${finding.wcagCriterion}</span>
        </div>
        <div class="finding-card__suggestion">${escapeHtml(finding.suggestion)}</div>
        <div class="finding-card__location">📍 ${escapeHtml(locationText)}</div>
    `;

    // Klik → navigeer naar bevinding in document
    card.addEventListener("click", () => navigateToFinding(finding));
    card.addEventListener("keydown", (e) => {
        if (e.key === "Enter" || e.key === " ") {
            e.preventDefault();
            navigateToFinding(finding);
        }
    });

    return card;
}

// ─── Filter ─────────────────────────────────────────────────────────────

function setFilter(filter: string): void {
    activeFilter = filter;

    // Update actieve filter-knop
    document.querySelectorAll(".filter-btn").forEach((btn) => {
        const el = btn as HTMLElement;
        el.classList.toggle("filter-btn--active", el.dataset.filter === filter);
    });

    // Herrender bevindingen
    if (lastResult) {
        renderFindings(lastResult.report.findings);
    }
}

// ─── Annotaties wissen ──────────────────────────────────────────────────

async function handleClear(): Promise<void> {
    try {
        const count = await clearAnnotations();

        // Reset UI
        lastResult = null;
        ($("btn-clear") as HTMLButtonElement).disabled = true;
        ($("btn-recheck") as HTMLButtonElement).disabled = true;
        showSection("empty");

        if (count > 0) {
            // Korte bevestiging (optioneel: toast notification)
            console.log(`${count} WCAG-annotaties verwijderd.`);
        }
    } catch (error) {
        console.error("Fout bij wissen annotaties:", error);
    }
}

// ─── Sectie management ──────────────────────────────────────────────────

type Section = "empty" | "progress" | "results" | "error";

function showSection(section: Section): void {
    // Verberg alles
    $("empty-state").hidden = true;
    $("progress-section").hidden = true;
    $("summary-section").hidden = true;
    $("findings-section").hidden = true;
    $("error-section").hidden = true;

    // Toon de juiste sectie
    switch (section) {
        case "empty":
            $("empty-state").hidden = false;
            break;
        case "progress":
            $("progress-section").hidden = false;
            break;
        case "results":
            $("summary-section").hidden = false;
            $("findings-section").hidden = false;
            break;
        case "error":
            $("error-section").hidden = false;
            break;
    }
}

function showError(message: string): void {
    $("error-message").textContent = message;
    showSection("error");
}

// ─── Hulpfuncties ───────────────────────────────────────────────────────

function escapeHtml(text: string): string {
    const div = document.createElement("div");
    div.textContent = text;
    return div.innerHTML;
}

function truncate(text: string, maxLength: number): string {
    if (text.length <= maxLength) return text;
    return text.substring(0, maxLength - 1) + "…";
}
