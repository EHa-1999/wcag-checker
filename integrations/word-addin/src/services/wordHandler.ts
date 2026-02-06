/**
 * Word Document Handler
 *
 * Brug tussen Office.js (Word API) en de NiFi WCAG Checker.
 * Verantwoordelijk voor:
 *   - Document ophalen als Blob via Office.js
 *   - WCAG-bevindingen als comments/annotaties plaatsen in het document
 *   - Navigatie naar bevindingen in het document
 */

import {
    checkDocument,
    WcagFinding,
    WcagReport,
    CheckResult,
    NifiError,
} from "../services/nifiClient";

// ─── Types ──────────────────────────────────────────────────────────────

export interface CheckProgress {
    phase: "preparing" | "uploading" | "checking" | "annotating" | "done" | "error";
    message: string;
    percent: number;
}

export type ProgressCallback = (progress: CheckProgress) => void;

// ─── Severity mapping ───────────────────────────────────────────────────

const SEVERITY_EMOJI: Record<string, string> = {
    ERROR: "🔴",
    WARNING: "🟡",
    INFO: "🔵",
};

const SEVERITY_LABEL: Record<string, string> = {
    ERROR: "Fout",
    WARNING: "Waarschuwing",
    INFO: "Info",
};

// ─── Hoofdfuncties ──────────────────────────────────────────────────────

/**
 * Voer een volledige WCAG-controle uit op het huidige document.
 *
 * Stappen:
 * 1. Haal het document op via Office.js
 * 2. Stuur naar NiFi
 * 3. Verwerk het rapport
 * 4. Plaats annotaties in Word
 */
export async function performCheck(onProgress?: ProgressCallback): Promise<CheckResult> {
    try {
        // Stap 1: Document ophalen
        onProgress?.({
            phase: "preparing",
            message: "Document voorbereiden...",
            percent: 10,
        });

        const docBlob = await getDocumentAsBlob();

        // Stap 2: Naar NiFi sturen
        onProgress?.({
            phase: "uploading",
            message: "Document versturen naar WCAG-service...",
            percent: 30,
        });

        const result = await checkDocument(docBlob);

        // Stap 3: Annotaties plaatsen
        if (result.report.findings.length > 0) {
            onProgress?.({
                phase: "annotating",
                message: `${result.report.summary.totalFindings} bevindingen gevonden, annotaties plaatsen...`,
                percent: 70,
            });

            await insertAnnotations(result.report);
        }

        onProgress?.({
            phase: "done",
            message: "Controle voltooid!",
            percent: 100,
        });

        return result;

    } catch (error) {
        const message = error instanceof NifiError
            ? error.message
            : `Onverwachte fout: ${(error as Error).message}`;

        onProgress?.({
            phase: "error",
            message,
            percent: 0,
        });

        throw error;
    }
}

/**
 * Haal het huidige Word-document op als Blob.
 *
 * Gebruikt Office.context.document.getFileAsync om het volledige
 * .docx bestand op te halen (inclusief afbeeldingen, stijlen, etc.)
 */
async function getDocumentAsBlob(): Promise<Blob> {
    return new Promise((resolve, reject) => {
        Office.context.document.getFileAsync(
            Office.FileType.Compressed,
            { sliceSize: 4194304 }, // 4 MB slices
            async (result) => {
                if (result.status !== Office.AsyncResultStatus.Succeeded) {
                    reject(new Error("Kan document niet ophalen: " + result.error.message));
                    return;
                }

                const file = result.value;
                const sliceCount = file.sliceCount;
                const slices: ArrayBuffer[] = [];

                try {
                    for (let i = 0; i < sliceCount; i++) {
                        const slice = await getSlice(file, i);
                        slices.push(slice);
                    }

                    file.closeAsync();

                    // Combineer alle slices tot één Blob
                    const blob = new Blob(slices, {
                        type: "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                    });

                    resolve(blob);
                } catch (sliceError) {
                    file.closeAsync();
                    reject(sliceError);
                }
            }
        );
    });
}

/**
 * Haal één slice op van het document-bestand.
 */
function getSlice(file: Office.File, index: number): Promise<ArrayBuffer> {
    return new Promise((resolve, reject) => {
        file.getSliceAsync(index, (result) => {
            if (result.status === Office.AsyncResultStatus.Succeeded) {
                resolve(result.value.data as ArrayBuffer);
            } else {
                reject(new Error(`Fout bij ophalen slice ${index}: ${result.error.message}`));
            }
        });
    });
}

// ─── Annotaties ─────────────────────────────────────────────────────────

/**
 * Plaats WCAG-bevindingen als Word-comments in het document.
 * Gebruikt de Word JavaScript API (Comment API).
 */
async function insertAnnotations(report: WcagReport): Promise<void> {
    await Word.run(async (context) => {
        const body = context.document.body;
        const paragraphs = body.paragraphs;
        paragraphs.load("items");
        await context.sync();

        // Groepeer bevindingen per paragraaf-index
        const findingsByParagraph = groupFindingsByParagraph(report.findings);

        // Plaats samenvattingscomment op eerste paragraaf
        if (paragraphs.items.length > 0 && report.findings.length > 0) {
            const summaryText = buildSummaryComment(report);
            const firstPara = paragraphs.items[0];
            const firstRange = firstPara.getRange("Whole");
            firstRange.insertComment(summaryText);
        }

        // Plaats individuele bevinding-comments
        for (const [paraIndexStr, findings] of Object.entries(findingsByParagraph)) {
            const paraIndex = parseInt(paraIndexStr, 10);
            if (paraIndex >= 0 && paraIndex < paragraphs.items.length) {
                const paragraph = paragraphs.items[paraIndex];
                const range = paragraph.getRange("Whole");
                const commentText = buildFindingsComment(findings);
                range.insertComment(commentText);
            }
        }

        await context.sync();
    });
}

/**
 * Groepeer bevindingen per paragraphIndex.
 * Als geen paragraphIndex beschikbaar is, gebruik bodyElementIndex.
 */
function groupFindingsByParagraph(findings: WcagFinding[]): Record<number, WcagFinding[]> {
    const grouped: Record<number, WcagFinding[]> = {};

    for (const finding of findings) {
        const idx = finding.location.paragraphIndex ?? finding.location.bodyElementIndex ?? -1;
        if (idx < 0) continue;

        if (!grouped[idx]) {
            grouped[idx] = [];
        }
        grouped[idx].push(finding);
    }

    return grouped;
}

/**
 * Bouw de samenvattingscomment-tekst.
 */
function buildSummaryComment(report: WcagReport): string {
    const s = report.summary;
    const lines = [
        `═══ WCAG Toegankelijkheidscontrole ═══`,
        ``,
        `Totaal: ${s.totalFindings} bevindingen`,
        `  ${SEVERITY_EMOJI.ERROR} Fouten: ${s.errors}`,
        `  ${SEVERITY_EMOJI.WARNING} Waarschuwingen: ${s.warnings}`,
        `  ${SEVERITY_EMOJI.INFO} Informatie: ${s.infos}`,
        ``,
        `WCAG-criteria met bevindingen: ${s.wcagCriteriaAffected}`,
        ``,
        `Bekijk de individuele comments voor details`,
        `per bevinding met locatie en aanbeveling.`,
    ];

    return lines.join("\n");
}

/**
 * Bouw een comment-tekst voor één of meerdere bevindingen op dezelfde locatie.
 */
function buildFindingsComment(findings: WcagFinding[]): string {
    if (findings.length === 1) {
        return formatSingleFinding(findings[0]);
    }

    // Meerdere bevindingen gecombineerd
    const lines = [`${findings.length} WCAG-bevindingen op deze locatie:`, ""];

    for (let i = 0; i < findings.length; i++) {
        const f = findings[i];
        lines.push(`── ${i + 1}/${findings.length} ──`);
        lines.push(formatSingleFinding(f));
        if (i < findings.length - 1) lines.push("");
    }

    return lines.join("\n");
}

/**
 * Formatteer één bevinding als leesbare tekst.
 */
function formatSingleFinding(f: WcagFinding): string {
    const emoji = SEVERITY_EMOJI[f.severity] || "⚪";
    const label = SEVERITY_LABEL[f.severity] || f.severity;

    return [
        `${emoji} ${label} — WCAG ${f.wcagCriterion} (niveau ${f.wcagLevel})`,
        ``,
        f.message,
        ``,
        `💡 Aanbeveling: ${f.suggestion}`,
        ``,
        `[${f.checkId}]`,
    ].join("\n");
}

// ─── Navigatie ──────────────────────────────────────────────────────────

/**
 * Navigeer naar een specifieke bevinding in het document.
 * Selecteert de paragraaf waar de bevinding zich bevindt.
 */
export async function navigateToFinding(finding: WcagFinding): Promise<void> {
    await Word.run(async (context) => {
        const paragraphs = context.document.body.paragraphs;
        paragraphs.load("items");
        await context.sync();

        const idx = finding.location.paragraphIndex ?? finding.location.bodyElementIndex;
        if (idx !== undefined && idx >= 0 && idx < paragraphs.items.length) {
            const paragraph = paragraphs.items[idx];
            const range = paragraph.getRange("Whole");
            range.select("Select");
            await context.sync();
        }
    });
}

/**
 * Verwijder alle WCAG-annotaties uit het document.
 * Zoekt comments van auteur "WCAG Toegankelijkheidscontrole".
 */
export async function clearAnnotations(): Promise<number> {
    let removedCount = 0;

    await Word.run(async (context) => {
        // Haal alle comments op
        const body = context.document.body;
        const comments = body.getComments();
        comments.load("items,items/content,items/authorName");
        await context.sync();

        // Verwijder comments die met onze samenvatting of check-ID beginnen
        for (const comment of comments.items) {
            const content = comment.content || "";
            if (
                content.includes("WCAG Toegankelijkheidscontrole") ||
                content.includes("WCAG-bevindingen") ||
                content.match(/\[([A-Z_]+_CHECK)\]/)
            ) {
                comment.delete();
                removedCount++;
            }
        }

        await context.sync();
    });

    return removedCount;
}
