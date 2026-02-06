package nl.overheid.wcag.model;

/**
 * Ondersteunde documenttypen voor WCAG-controle.
 */
public enum DocumentType {

    DOCX("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
    XLSX("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
    PPTX("pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation");

    private final String extension;
    private final String mimeType;

    DocumentType(String extension, String mimeType) {
        this.extension = extension;
        this.mimeType = mimeType;
    }

    public String getExtension() { return extension; }
    public String getMimeType() { return mimeType; }

    /**
     * Detecteer documenttype op basis van bestandsnaam.
     *
     * @param filename bestandsnaam met extensie
     * @return het documenttype
     * @throws IllegalArgumentException als het type niet ondersteund is
     */
    public static DocumentType fromFilename(String filename) {
        if (filename == null) {
            throw new IllegalArgumentException("Bestandsnaam is vereist");
        }
        String lower = filename.toLowerCase().trim();
        if (lower.endsWith(".docx")) return DOCX;
        if (lower.endsWith(".xlsx")) return XLSX;
        if (lower.endsWith(".pptx")) return PPTX;
        throw new IllegalArgumentException(
                "Niet-ondersteund bestandstype: " + filename
                        + ". Ondersteunde formaten: .docx, .xlsx, .pptx");
    }

    /**
     * Controleer of een bestandsnaam een ondersteund type heeft.
     */
    public static boolean isSupported(String filename) {
        if (filename == null) return false;
        String lower = filename.toLowerCase().trim();
        return lower.endsWith(".docx") || lower.endsWith(".xlsx") || lower.endsWith(".pptx");
    }
}
