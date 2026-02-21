package eu.artofcoding.erechnung.domain.zugferd;

import org.mustangproject.BankDetails;
import org.mustangproject.Contact;
import org.mustangproject.TradeParty;

import java.text.DateFormat;
import java.text.ParseException;
import java.util.Date;

import static eu.artofcoding.erechnung.domain.data.ExcelLookup.Types.CUSTOMERS;
import static eu.artofcoding.erechnung.domain.data.ExcelLookup.customerData;
import static eu.artofcoding.erechnung.domain.data.ExcelLookup.numberRange;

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

    static TradeParty tenantAsTradeParty(Tenant tenant) {
        return new TradeParty(
                tenant.name(),
                tenant.address(), tenant.zip(), tenant.city(), "DE")
                .addTaxID(tenant.taxId())
                .addVATID(tenant.vatId())
                .addBankDetails(new BankDetails(tenant.iban(), tenant.bic()));
    }

    static Date parseToDate(String date) {
        try {
            return DateFormat.getDateInstance().parse(date);
        } catch (ParseException e) {
            throw new RuntimeException(e);
        }
    }

}
