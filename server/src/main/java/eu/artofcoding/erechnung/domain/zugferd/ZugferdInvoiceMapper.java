package eu.artofcoding.erechnung.domain.zugferd;

import static eu.artofcoding.erechnung.domain.data.Constants.SMALL_BUSINESS_EXEMPTION;

import eu.artofcoding.erechnung.domain.data.Constants;
import eu.artofcoding.erechnung.domain.invoice.Buyer;
import eu.artofcoding.erechnung.domain.invoice.InvoiceDescription;
import eu.artofcoding.erechnung.domain.invoice.InvoiceLine;
import eu.artofcoding.erechnung.domain.invoice.Seller;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import org.mustangproject.BankDetails;
import org.mustangproject.Contact;
import org.mustangproject.Invoice;
import org.mustangproject.Item;
import org.mustangproject.Product;
import org.mustangproject.TradeParty;

/**
 * Builds a Mustang invoice from the JSON description using the same trade-party data the Excel path
 * sends (name, address, tax ids, bank account, contact).
 */
public final class ZugferdInvoiceMapper {

    /** Standard rated. Used when the line VAT is greater than zero. */
    static final String TAX_STANDARD = "S";

    /** Zero rated. Used when a line has no VAT and the seller is not a small business. */
    static final String TAX_ZERO = "Z";

    /** Exempt. Small-business sellers use the same § 19 UStG sentence as the Excel path. */
    static final String TAX_EXEMPT = "E";

    private ZugferdInvoiceMapper() {
        throw new AssertionError();
    }

    public static Invoice toInvoice(InvoiceDescription description) {
        var invoice =
                new Invoice()
                        .setNumber(description.invoiceNumber())
                        .setIssueDate(toDate(description.issueDate()))
                        .setDueDate(toDate(description.dueDate()))
                        .setDetailedDeliveryPeriod(
                                toDate(description.deliveryPeriodStart()),
                                toDate(description.deliveryPeriodEnd()))
                        .setSender(seller(description.seller()))
                        .setRecipient(buyer(description.buyer()))
                        .setCurrency(description.currency());
        var smallBusiness = description.seller().smallBusiness();
        for (var line : description.lines()) {
            invoice.addItem(toItem(line, smallBusiness));
        }
        return invoice;
    }

    private static TradeParty seller(Seller seller) {
        var party =
                new TradeParty(
                                seller.name(),
                                seller.address(),
                                seller.zip(),
                                seller.city(),
                                seller.country())
                        .addTaxID(seller.taxId())
                        .addBankDetails(new BankDetails(seller.iban(), seller.bic()));
        if (seller.vatId() != null && !seller.vatId().isBlank()) {
            party.addVATID(seller.vatId());
        } else {
            // BR-CO-26 does not count the tax registration (BT-32). A small business
            // with only a Steuernummer is identified by that number as BT-29.
            party.setID(seller.taxId());
        }
        if (!seller.contact().isBlank()) {
            party.setContact(new Contact(seller.contact(), "", ""));
        }
        return party;
    }

    private static TradeParty buyer(Buyer buyer) {
        var party =
                new TradeParty(
                                buyer.name(),
                                buyer.address(),
                                buyer.zip(),
                                buyer.city(),
                                buyer.country())
                        .setID(buyer.id());
        if (!buyer.contactName().isBlank() || !buyer.email().isBlank()) {
            party.setContact(new Contact(buyer.contactName(), "", buyer.email()));
        }
        return party;
    }

    private static Item toItem(InvoiceLine line, boolean smallBusiness) {
        var vat = line.vatApplied(smallBusiness);
        var product = new Product(line.name(), line.description(), Constants.UNIT_PIECE, vat);
        applyTaxCategory(product, vat, smallBusiness);
        return new Item(product, line.unitPrice(), line.quantity());
    }

    private static void applyTaxCategory(Product product, BigDecimal vat, boolean smallBusiness) {
        if (smallBusiness) {
            product.setTaxCategoryCode(TAX_EXEMPT);
            product.setTaxExemptionReason(SMALL_BUSINESS_EXEMPTION);
            return;
        }
        product.setTaxCategoryCode(vat.signum() == 0 ? TAX_ZERO : TAX_STANDARD);
    }

    private static Date toDate(LocalDate date) {
        return Date.from(date.atStartOfDay(ZoneId.systemDefault()).toInstant());
    }
}
