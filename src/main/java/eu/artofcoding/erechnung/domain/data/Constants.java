package eu.artofcoding.erechnung.domain.data;

public final class Constants {

    public static final String UNIT_PIECE = "C62";

    public static final String TAX_STANDARD = "S";

    public static final String TAX_EXEMPT = "E";

    public static final String TAX_ZERO = "Z";

    /**
     * Sentence required on a German small-business invoice (§ 19 UStG).
     */
    public static final String SMALL_BUSINESS_EXEMPTION =
            "Gemäß § 19 UStG wird keine Umsatzsteuer berechnet.";

    public static final String EN16931_PROFILE = "EN16931";

    private Constants() {
        throw new AssertionError();
    }

}
