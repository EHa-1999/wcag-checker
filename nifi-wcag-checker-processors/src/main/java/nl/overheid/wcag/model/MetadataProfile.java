package nl.overheid.wcag.model;

/**
 * Metadataprofielen voor documentcontrole.
 *
 * <p>Bepaalt welke metadata-velden worden gecontroleerd:
 * <ul>
 *   <li><b>WCAG</b> — Alleen titel en taal (WCAG 2.4.2 en 3.1.1)</li>
 *   <li><b>MDTO_BASIS</b> — WCAG + auteur, onderwerp, trefwoorden</li>
 *   <li><b>MDTO_UITGEBREID</b> — Alle velden inclusief categorie, datums, status</li>
 * </ul>
 *
 * @see <a href="https://www.nationaalarchief.nl/archiveren/mdto">MDTO standaard</a>
 */
public enum MetadataProfile {

    /**
     * Alleen WCAG-verplichte velden: titel en taal.
     */
    WCAG("WCAG 2.1 AA", "Alleen titel en taal"),

    /**
     * WCAG + basisvelden voor informatiehuishouding:
     * auteur, onderwerp, trefwoorden.
     */
    MDTO_BASIS("MDTO Basis", "WCAG + auteur, onderwerp, trefwoorden"),

    /**
     * Volledig profiel inclusief categorie, opmerkingen,
     * aanmaakdatum, wijzigingsdatum, status.
     */
    MDTO_UITGEBREID("MDTO Uitgebreid", "Alle metadata-velden");

    private final String displayName;
    private final String description;

    MetadataProfile(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }

    public String getDisplayName() { return displayName; }
    public String getDescription() { return description; }

    /**
     * Parse een profiel uit een string (case-insensitive).
     * Valt terug op WCAG als het niet herkend wordt.
     */
    public static MetadataProfile fromString(String value) {
        if (value == null || value.trim().isEmpty()) {
            return WCAG;
        }
        try {
            return valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return WCAG;
        }
    }
}
