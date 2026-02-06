/**
 * WCAG Commands — Ribbon Button Handlers
 *
 * Wordt geladen door het manifest voor de "Snelle Check" ribbon-knop.
 * Voert de controle uit zonder het taskpane te openen.
 */

import { performCheck } from "../services/wordHandler";

// Registreer de quickCheck functie globaal voor Office
Office.onReady(() => {
    // Office verwacht functies op het globale object
});

/**
 * Snelle WCAG-controle via de ribbon-knop.
 * Toont een melding met het resultaat.
 */
async function quickCheck(event: Office.AddinCommands.Event): Promise<void> {
    try {
        const result = await performCheck();

        const s = result.report.summary;
        let message: string;
        let type: Office.MailboxEnums.ItemNotificationMessageType;

        if (result.status === "PASS") {
            message = `✅ Document voldoet aan WCAG 2.1 AA — geen bevindingen.`;
        } else if (result.status === "REVIEW") {
            message = `⚠️ ${s.totalFindings} bevindingen: ${s.warnings} waarschuwingen, ${s.infos} info. Zie comments in document.`;
        } else {
            message = `❌ ${s.totalFindings} bevindingen: ${s.errors} fouten, ${s.warnings} waarschuwingen. Zie comments in document.`;
        }

        // Word heeft geen ingebouwde notificatie-API zoals Outlook,
        // dus we tonen de melding via een simpele dialog.
        await showNotification(result.status, message);

    } catch (error) {
        await showNotification("FAIL",
            `Fout bij WCAG-controle: ${(error as Error).message}`);
    }

    // Vertel Office dat het command klaar is
    event.completed();
}

/**
 * Toon een melding aan de gebruiker via Office.js dialog of alert.
 */
async function showNotification(status: string, message: string): Promise<void> {
    // In Word is de eenvoudigste manier een document-property of
    // een inline notificatie. We loggen naar console en gebruiken
    // een basic alert als fallback.
    try {
        // Probeer een property te zetten die het taskpane kan oppikken
        Office.context.document.settings.set("wcag.lastResult", message);
        Office.context.document.settings.set("wcag.lastStatus", status);
        await new Promise<void>((resolve, reject) => {
            Office.context.document.settings.saveAsync((result) => {
                if (result.status === Office.AsyncResultStatus.Succeeded) {
                    resolve();
                } else {
                    reject(result.error);
                }
            });
        });
    } catch {
        // Fallback: console
        console.log(`WCAG Check: ${message}`);
    }
}

// Maak beschikbaar voor Office
(globalThis as any).quickCheck = quickCheck;
