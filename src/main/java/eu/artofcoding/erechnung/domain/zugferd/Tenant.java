package eu.artofcoding.erechnung.domain.zugferd;

import static eu.artofcoding.erechnung.domain.data.ExcelLookup.tenantData;

record Tenant(String id, String name, String address, String zip, String city, String country,
              String contact, String taxId, String vatId, String iban, String bic, boolean smallBusiness) {

    static Tenant of(String tenantId) {
        var tenant = tenantData(tenantId);
        return new Tenant(
                tenantId,
                tenant.get("FIRMA"),
                tenant.get("ANSCHRIFT"),
                tenant.get("PLZ"),
                tenant.get("ORT"),
                "DE",
                tenant.get("ANSPRECHPARTNER"),
                tenant.get("STEUERNR"),
                tenant.get("USt ID"),
                tenant.get("IBAN"),
                tenant.get("BIC"),
                tenant.get("KLEINUNTERNEHMER").equalsIgnoreCase("J")
        );
    }

}
