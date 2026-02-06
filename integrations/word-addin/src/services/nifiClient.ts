/**
 * NiFi WCAG Checker API Client
 *
 * Communiceert met de Apache NiFi backend via de ListenHTTP endpoint.
 * Stuurt het document als multipart/form-data en ontvangt:
 *   - Bij source.application = "ms-word": een geannoteerd .docx terug
 *   - Anders: een JSON-rapport
 */

// ─── Types ──────────────────────────────────────────────────────────────

export interface WcagFindingLocation {
    type: "PARAGRAPH" | "IMAGE" | "TABLE" | "TABLE_CELL" | "SECTION" | "DOCUMENT" | "LIST_ITEM";
    bodyElementIndex: number;
    paragraphIndex?: number;
    imageId?: string;
    imageName?: string;
    tableIndex?: number;
    rowIndex?: number;
    cellIndex?: number;
    textSnippet?: string;
}

export interface WcagFinding {
    checkId: string;
    severity: "ERROR" | "WARNING" | "INFO";
    wcagCriterion: string;
    wcagLevel: "A" | "AA" | "AAA";
    message: string;
    suggestion: string;
    location: WcagFindingLocation;
}

export interface WcagReportSummary {
    errors: number;
    warnings: number;
    infos: number;
    totalFindings: number;
    wcagCriteriaAffected: number;
    findingsPerCheck: Record<string, number>;
}

export interface WcagReport {
    documentId: string;
    sourceApplication: string;
    callbackUrl: string | null;
    timestamp: string;
    summary: WcagReportSummary;
    findings: WcagFinding[];
}

export type WcagStatus = "PASS" | "REVIEW" | "FAIL";

export interface CheckResult {
    report: WcagReport;
    status: WcagStatus;
    annotatedDocumentBase64?: string; // Geannoteerd docx als base64
}

// ─── Configuratie ───────────────────────────────────────────────────────

const DEFAULT_CONFIG = {
    /** NiFi ListenHTTP endpoint URL */
    nifiEndpoint: "https://localhost:8443/wcag/check",
    /** Timeout in milliseconden */
    timeout: 60000,
    /** Bron-applicatie identifier */
    sourceApplication: "ms-word",
};

export type NifiConfig = typeof DEFAULT_CONFIG;

let config: NifiConfig = { ...DEFAULT_CONFIG };

/**
 * Configureer het NiFi endpoint.
 * Wordt bij opstarten aangeroepen vanuit de taskpane settings.
 */
export function configure(overrides: Partial<NifiConfig>): void {
    config = { ...config, ...overrides };
}

export function getConfig(): Readonly<NifiConfig> {
    return config;
}

// ─── API Client ─────────────────────────────────────────────────────────

/**
 * Stuurt het huidige document naar NiFi voor WCAG-controle.
 *
 * Flow:
 * 1. Haal OOXML op via Office.js
 * 2. Converteer naar een .docx Blob (OOXML is al een valid docx package)
 * 3. POST naar NiFi als multipart/form-data met de juiste headers
 * 4. Ontvang JSON-rapport + optioneel geannoteerd document terug
 */
export async function checkDocument(documentBlob: Blob, documentId?: string): Promise<CheckResult> {
    const formData = new FormData();
    formData.append("file", documentBlob, "document.docx");

    const headers: Record<string, string> = {
        "source.application": config.sourceApplication,
    };

    if (documentId) {
        headers["source.document.id"] = documentId;
    }

    const controller = new AbortController();
    const timeoutId = setTimeout(() => controller.abort(), config.timeout);

    try {
        const response = await fetch(config.nifiEndpoint, {
            method: "POST",
            headers,
            body: formData,
            signal: controller.signal,
        });

        clearTimeout(timeoutId);

        if (!response.ok) {
            const errorText = await response.text().catch(() => "Geen foutmelding beschikbaar");
            throw new NifiError(
                `NiFi gaf statuscode ${response.status}: ${errorText}`,
                response.status
            );
        }

        const contentType = response.headers.get("content-type") || "";

        // Als NiFi een geannoteerd docx terugstuurt (ms-word use case)
        if (contentType.includes("openxmlformats") || contentType.includes("octet-stream")) {
            return await handleAnnotatedResponse(response);
        }

        // Anders: JSON-rapport
        return await handleJsonResponse(response);

    } catch (error) {
        clearTimeout(timeoutId);

        if (error instanceof NifiError) throw error;

        if (error instanceof DOMException && error.name === "AbortError") {
            throw new NifiError(
                `Timeout: NiFi reageerde niet binnen ${config.timeout / 1000} seconden.`,
                408
            );
        }

        throw new NifiError(
            `Kan geen verbinding maken met NiFi (${config.nifiEndpoint}): ${(error as Error).message}`,
            0
        );
    }
}

/**
 * Verwerk een response die een geannoteerd .docx bevat.
 * NiFi stuurt het rapport als X-Wcag-Report header (base64 JSON)
 * of als een multipart response.
 */
async function handleAnnotatedResponse(response: Response): Promise<CheckResult> {
    const docBlob = await response.blob();
    const docBase64 = await blobToBase64(docBlob);

    // Probeer het rapport uit de header te halen
    const reportHeader = response.headers.get("X-Wcag-Report");
    let report: WcagReport;

    if (reportHeader) {
        try {
            report = JSON.parse(atob(reportHeader));
        } catch {
            report = createFallbackReport();
        }
    } else {
        // Doe een aparte call voor het rapport als het niet in de header zit
        report = createFallbackReport();
    }

    // Status uit headers
    const status = (response.headers.get("X-Wcag-Status") || determineStatus(report)) as WcagStatus;

    return {
        report,
        status,
        annotatedDocumentBase64: docBase64,
    };
}

/**
 * Verwerk een JSON-rapport response.
 */
async function handleJsonResponse(response: Response): Promise<CheckResult> {
    const report: WcagReport = await response.json();
    const status = determineStatus(report);

    return { report, status };
}

// ─── Hulpfuncties ───────────────────────────────────────────────────────

function determineStatus(report: WcagReport): WcagStatus {
    if (report.summary.errors > 0) return "FAIL";
    if (report.summary.warnings > 0) return "REVIEW";
    return "PASS";
}

function createFallbackReport(): WcagReport {
    return {
        documentId: "",
        sourceApplication: config.sourceApplication,
        callbackUrl: null,
        timestamp: new Date().toISOString(),
        summary: {
            errors: 0,
            warnings: 0,
            infos: 0,
            totalFindings: 0,
            wcagCriteriaAffected: 0,
            findingsPerCheck: {},
        },
        findings: [],
    };
}

function blobToBase64(blob: Blob): Promise<string> {
    return new Promise((resolve, reject) => {
        const reader = new FileReader();
        reader.onloadend = () => {
            const result = reader.result as string;
            // Verwijder data URL prefix
            const base64 = result.split(",")[1] || result;
            resolve(base64);
        };
        reader.onerror = reject;
        reader.readAsDataURL(blob);
    });
}

// ─── Custom Error ───────────────────────────────────────────────────────

export class NifiError extends Error {
    public statusCode: number;

    constructor(message: string, statusCode: number) {
        super(message);
        this.name = "NifiError";
        this.statusCode = statusCode;
    }
}
