package eu.artofcoding.erechnung.domain.zugferd;

import org.mustangproject.BankDetails;
import org.mustangproject.Contact;
import org.mustangproject.TradeParty;

import java.text.DateFormat;
import java.text.ParseException;
import java.util.Date;

import static eu.artofcoding.erechnung.data.ExcelLookup.Types.CUSTOMERS;
import static eu.artofcoding.erechnung.data.ExcelLookup.*;

final class ZugferdConverter {

    private ZugferdConverter() {
        throw new AssertionError();
    }

    static TradeParty customerAsTradeParty(String customerId) {
        var customer = customerData(customerId);
        return new TradeParty(customer.get("FIRMA1"),
                customer.get("ANSCHRIFT"), customer.get("PLZ"), customer.get("ORT"), "DE")
                .setContact(new Contact("%s %s".formatted(customer.get("AP_VORNAME"), customer.get("AP_NACHNAME")),
                        "", customer.get("EMAIL")))
                .setID(numberRange(CUSTOMERS) + customer.get("KUNDENR"));
    }

    static TradeParty tenantAsTradeParty(String tenantId) {
        var tenant = tenantData(tenantId);
        return new TradeParty(
                tenant.get("FIRMA"),
                tenant.get("ANSCHRIFT"), tenant.get("PLZ"), tenant.get("ORT"), "DE")
                .addTaxID(tenant.get("STEUERNR"))
                .addVATID(tenant.get("USTID"))
                .addBankDetails(new BankDetails(tenant.get("IBAN"), tenant.get("BIC")));
    }

    static Date parseToDate(String date) {
        try {
            return DateFormat.getDateInstance().parse(date);
        } catch (ParseException e) {
            throw new RuntimeException(e);
        }
    }

}
