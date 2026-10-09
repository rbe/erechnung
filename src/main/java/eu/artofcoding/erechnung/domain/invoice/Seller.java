package eu.artofcoding.erechnung.domain.invoice;

import eu.artofcoding.erechnung.domain.InvoiceException;

import java.util.Locale;

/**
 * Seller (Excel: Mandant) of an outbound invoice.
 *
 * @param smallBusiness Kleinunternehmer flag. When true, line VAT is exported as zero.
 */
public record Seller(String name, String address, String zip, String city, String country, String contact,
                     String taxId, String vatId, String iban, String bic, boolean smallBusiness) {

    public Seller {
        name = requireText(name, TemplateFields.SELLER_NAME);
        address = requireText(address, TemplateFields.SELLER_ADDRESS);
        zip = requireText(zip, TemplateFields.SELLER_ZIP);
        city = requireText(city, TemplateFields.SELLER_CITY);
        country = requireCountry(country, TemplateFields.SELLER_COUNTRY);
        contact = contact == null ? "" : contact.trim();
        taxId = requireText(taxId, TemplateFields.SELLER_TAX_ID);
        vatId = requireText(vatId, TemplateFields.SELLER_VAT_ID).toUpperCase(Locale.ROOT);
        iban = normalizeIban(iban);
        bic = normalizeBic(bic);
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
            throw new InvoiceException("Invoice field '" + field + "' must be a 2-letter country code");
        }
        return country;
    }

    private static String normalizeIban(String value) {
        var iban = requireText(value, TemplateFields.SELLER_IBAN).replace(" ", "").toUpperCase(Locale.ROOT);
        if (iban.length() < 15 || iban.length() > 34) {
            throw new InvoiceException("Invoice field '" + TemplateFields.SELLER_IBAN + "' must be 15 to 34 characters");
        }
        return iban;
    }

    private static String normalizeBic(String value) {
        var bic = requireText(value, TemplateFields.SELLER_BIC).replace(" ", "").toUpperCase(Locale.ROOT);
        if (bic.length() != 8 && bic.length() != 11) {
            throw new InvoiceException("Invoice field '" + TemplateFields.SELLER_BIC + "' must be 8 or 11 characters");
        }
        return bic;
    }

}
