package eu.artofcoding.erechnung.domain.data;

import java.util.Locale;

/**
 * German state, as stored in the workbook column {@code BUNDESLAND}. Accepts the official
 * two-letter code or the state name.
 */
public enum Bundesland {
    BW,
    BY,
    BE,
    BB,
    HB,
    HH,
    HE,
    MV,
    NI,
    NW,
    RP,
    SL,
    SN,
    ST,
    SH,
    TH;

    public static Bundesland parse(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("BUNDESLAND is empty");
        }
        var normalized = raw.trim().toUpperCase(Locale.GERMAN).replace(' ', '-');
        return switch (normalized) {
            case "BW", "BADEN-WÜRTTEMBERG", "BADEN-WUERTTEMBERG" -> BW;
            case "BY", "BAYERN" -> BY;
            case "BE", "BERLIN" -> BE;
            case "BB", "BRANDENBURG" -> BB;
            case "HB", "BREMEN" -> HB;
            case "HH", "HAMBURG" -> HH;
            case "HE", "HESSEN" -> HE;
            case "MV", "MECKLENBURG-VORPOMMERN" -> MV;
            case "NI", "NIEDERSACHSEN" -> NI;
            case "NW", "NRW", "NORDRHEIN-WESTFALEN" -> NW;
            case "RP", "RHEINLAND-PFALZ" -> RP;
            case "SL", "SAARLAND" -> SL;
            case "SN", "SACHSEN" -> SN;
            case "ST", "SACHSEN-ANHALT" -> ST;
            case "SH", "SCHLESWIG-HOLSTEIN" -> SH;
            case "TH", "THÜRINGEN", "THUERINGEN" -> TH;
            default ->
                    throw new IllegalArgumentException(
                            "BUNDESLAND must be a German state code (BW, BY, BE, BB, HB, HH, HE, MV, NI, NW, RP, SL, SN, ST, SH, TH): "
                                    + raw);
        };
    }
}
