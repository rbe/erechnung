package eu.artofcoding.erechnung.domain.zugferd;

import eu.artofcoding.erechnung.domain.data.Bundesland;

import java.util.Map;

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

record Tenant(String id, String name, String address, String zip, String city, String country,
              Bundesland bundesland, String contact, String taxId, String vatId, String iban, String bic,
              boolean smallBusiness) {

    static Tenant of(String tenantId) {
        return fromRow(tenantId, tenantData(tenantId));
    }

    static Tenant fromRow(String tenantId, Map<String, String> tenant) {
        var smallBusinessFlag = tenant.get(KLEINUNTERNEHMER);
        return new Tenant(
                tenantId,
                tenant.get(FIRMA),
                tenant.get(ANSCHRIFT),
                tenant.get(PLZ),
                tenant.get(ORT),
                ZugferdConverter.countryCode(tenant.get(LAND)),
                Bundesland.parse(tenant.get(BUNDESLAND)),
                tenant.get(ANSPRECHPARTNER),
                tenant.get(STEUERNR),
                blankToNull(tenant.get(USTID)),
                tenant.get(IBAN),
                tenant.get(BIC),
                smallBusinessFlag != null && smallBusinessFlag.equalsIgnoreCase("J")
        );
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value;
    }

}
