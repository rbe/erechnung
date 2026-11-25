package eu.artofcoding.erechnung.domain.invoice;

import eu.artofcoding.erechnung.domain.InvoiceException;
import java.util.Locale;

/** Buyer (Excel: Kunde) of an outbound invoice. */
public record Buyer(
        String id,
        String name,
        String address,
        String zip,
        String city,
        String country,
        String contactName,
        String email) {

    public Buyer {
        id = requireText(id, TemplateFields.BUYER_ID);
        name = requireText(name, TemplateFields.BUYER_NAME);
        address = requireText(address, TemplateFields.BUYER_ADDRESS);
        zip = requireText(zip, TemplateFields.BUYER_ZIP);
        city = requireText(city, TemplateFields.BUYER_CITY);
        country = requireCountry(country, TemplateFields.BUYER_COUNTRY);
        contactName = contactName == null ? "" : contactName.trim();
        email = email == null ? "" : email.trim();
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new InvoiceException("Invoice field '" + field + "' is required");
        }
        return value.trim();
    }

    private static String requireCountry(String value, String field) {
        var country = requireText(value, field).toUpperCase(Locale.ROOT);
        if (country.length() != 2) {
            throw new InvoiceException(
                    "Invoice field '" + field + "' must be a 2-letter country code");
        }
        return country;
    }
}
