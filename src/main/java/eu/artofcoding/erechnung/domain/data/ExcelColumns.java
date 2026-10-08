package eu.artofcoding.erechnung.domain.data;

/**
 * Column titles of the tenant workbook. One workbook belongs to one tenant.
 */
public final class ExcelColumns {

    public static final String MANDANT = "MANDANT";
    public static final String PREFIX = "PREFIX";
    public static final String BEZEICHNUNG = "Bezeichnung";

    public static final String FIRMA = "FIRMA";
    public static final String ANSCHRIFT = "ANSCHRIFT";
    public static final String PLZ = "PLZ";
    public static final String ORT = "ORT";
    public static final String BUNDESLAND = "BUNDESLAND";
    public static final String LAND = "LAND";
    public static final String ANSPRECHPARTNER = "ANSPRECHPARTNER";
    public static final String STEUERNR = "STEUERNR";
    public static final String USTID = "USTID";
    public static final String IBAN = "IBAN";
    public static final String BIC = "BIC";
    public static final String KLEINUNTERNEHMER = "KLEINUNTERNEHMER";

    public static final String KUNDENR = "KUNDENR";
    public static final String FIRMA1 = "FIRMA1";
    public static final String AP_VORNAME = "AP_VORNAME";
    public static final String AP_NACHNAME = "AP_NACHNAME";
    public static final String EMAIL = "EMAIL";
    public static final String ZBED_TAGE = "ZBED_TAGE";
    public static final String ZBED_TEXT = "ZBED_TEXT";

    public static final String RECHNUNGNR = "RECHNUNGNR";
    public static final String RECHNUNGSDATUM = "RECHNUNGSDATUM";
    public static final String LEISTUNGSZEITRAUM_START = "LEISTUNGSZEITRAUM START";
    public static final String LEISTUNGSZEITRAUM_ENDE = "LEISTUNGSZEITRAUM ENDE";

    public static final String BEZEICHNUNG_POSITION = "BEZEICHNUNG";
    public static final String BESCHREIBUNG = "BESCHREIBUNG";
    public static final String ANZAHL = "ANZAHL";
    public static final String EINZELPREIS = "EINZELPREIS";
    public static final String MWST = "MWST";

    public static final String SHEET_TENANTS = "Mandanten";
    public static final String SHEET_NUMBER_RANGES = "Nummernkreise";
    public static final String SHEET_CUSTOMERS = "Kunden";
    public static final String SHEET_INVOICES = "Rechnungen";
    public static final String SHEET_LINE_ITEMS = "Rechnungspositionen";

    private ExcelColumns() {
        throw new AssertionError();
    }

}
