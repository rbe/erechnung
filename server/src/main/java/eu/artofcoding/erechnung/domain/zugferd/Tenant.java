package eu.artofcoding.erechnung.domain.zugferd;

import static eu.artofcoding.erechnung.domain.data.ExcelColumns.ANSCHRIFT;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.ANSPRECHPARTNER;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.BIC;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.BUNDESLAND;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.FIRMA;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.IBAN;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.KLEINUNTERNEHMER;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.LAND;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.ORT;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.PLZ;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.STEUERNR;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.USTID;
import static eu.artofcoding.erechnung.domain.data.ExcelLookup.tenantData;

import eu.artofcoding.erechnung.domain.data.Bundesland;
import java.util.Map;

record Tenant(
        String id,
        String name,
        String address,
        String zip,
        String city,
        String country,
        Bundesland bundesland,
        String contact,
        String taxId,
        String vatId,
        String iban,
        String bic,
        boolean smallBusiness) {

    static Tenant of(String tenantId) {
        return fromRow(tenantId, tenantData(tenantId));
    }

    static Tenant fromRow(String tenantId, Map<String, String> tenant) {
        var smallBusinessFlag = tenant.get(KLEINUNTERNEHMER);
        return new Tenant(
                tenantId,
                requireText(tenant.get(FIRMA), FIRMA),
                requireText(tenant.get(ANSCHRIFT), ANSCHRIFT),
                requireText(tenant.get(PLZ), PLZ),
                requireText(tenant.get(ORT), ORT),
                ZugferdConverter.countryCode(tenant.get(LAND)),
                Bundesland.parse(tenant.get(BUNDESLAND)),
                tenant.get(ANSPRECHPARTNER),
                requireText(tenant.get(STEUERNR), STEUERNR),
                blankToNull(tenant.get(USTID)),
                requireText(tenant.get(IBAN), IBAN),
                requireText(tenant.get(BIC), BIC),
                smallBusinessFlag != null && smallBusinessFlag.equalsIgnoreCase("J"));
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is empty");
        }
        return value.trim();
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value;
    }
}
