package eu.artofcoding.erechnung.domain.zugferd;

import org.mustangproject.BankDetails;
import org.mustangproject.Contact;
import org.mustangproject.TradeParty;

import java.time.LocalDate;
import java.util.Date;
import java.util.Locale;
import java.util.Map;

import static eu.artofcoding.erechnung.domain.data.ExcelColumns.ANSCHRIFT;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.AP_NACHNAME;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.AP_VORNAME;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.EMAIL;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.FIRMA1;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.KUNDENR;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.LAND;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.ORT;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.PLZ;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.USTID;
import static eu.artofcoding.erechnung.domain.data.ExcelLookup.Types.CUSTOMERS;
import static eu.artofcoding.erechnung.domain.data.ExcelLookup.customerData;
import static eu.artofcoding.erechnung.domain.data.ExcelLookup.numberRange;
import static eu.artofcoding.erechnung.domain.data.PaymentDueDate.toDate;

final class ZugferdConverter {

    private ZugferdConverter() {
        throw new AssertionError();
    }

    static TradeParty customerAsTradeParty(String tenantId, String customerId) {
        var customer = customerData(customerId);
        var party = new TradeParty(customer.get(FIRMA1),
                customer.get(ANSCHRIFT), customer.get(PLZ), customer.get(ORT), country(customer))
                .setID(numberRange(CUSTOMERS, tenantId) + customer.get(KUNDENR));
        var vatId = customer.get(USTID);
        if (vatId != null && !vatId.isBlank()) {
            party.addVATID(vatId);
        }
        addContactIfPresent(party, customer);
        return party;
    }

    static TradeParty tenantAsTradeParty(Tenant tenant) {
        var party = new TradeParty(
                tenant.name(),
                tenant.address(), tenant.zip(), tenant.city(), tenant.country())
                .addTaxID(tenant.taxId())
                .addBankDetails(new BankDetails(tenant.iban(), tenant.bic()));
        if (tenant.vatId() != null) {
            party.addVATID(tenant.vatId());
        }
        return party;
    }

    static Date parseToDate(String isoDate) {
        return toDate(LocalDate.parse(isoDate));
    }

    private static void addContactIfPresent(TradeParty party, Map<String, String> customer) {
        var first = blank(customer.get(AP_VORNAME));
        var last = blank(customer.get(AP_NACHNAME));
        var email = blank(customer.get(EMAIL));
        var name = (first + " " + last).trim();
        if (name.isEmpty() && email.isEmpty()) {
            return;
        }
        party.setContact(new Contact(name, "", email));
    }

    private static String country(Map<String, String> row) {
        var land = row.get(LAND);
        if (land == null || land.isBlank()) {
            return "DE";
        }
        if (land.length() == 2 && Character.isLetter(land.charAt(0)) && Character.isLetter(land.charAt(1))) {
            return land.toUpperCase(Locale.ROOT);
        }
        throw new IllegalArgumentException("LAND must be an ISO 3166-1 alpha-2 code: " + land);
    }

    private static String blank(String value) {
        return value == null ? "" : value.trim();
    }

}
