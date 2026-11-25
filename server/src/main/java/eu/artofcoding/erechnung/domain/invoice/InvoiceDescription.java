package eu.artofcoding.erechnung.domain.invoice;

import eu.artofcoding.erechnung.domain.InvoiceException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Invoice data that replaces one Excel invoice (header, buyer, seller, and lines) for the
 * Writer-template command.
 *
 * @param totals header totals. When the caller passes totals they must match the lines; otherwise
 *     the totals are calculated from the lines.
 */
public record InvoiceDescription(
        String invoiceNumber,
        LocalDate issueDate,
        LocalDate deliveryPeriodStart,
        LocalDate deliveryPeriodEnd,
        LocalDate dueDate,
        String currency,
        Seller seller,
        Buyer buyer,
        List<InvoiceLine> lines,
        InvoiceTotals totals) {

    public InvoiceDescription {
        invoiceNumber = requireText(invoiceNumber, TemplateFields.INVOICE_NUMBER);
        if (issueDate == null) {
            throw new InvoiceException(
                    "Invoice field '" + TemplateFields.ISSUE_DATE + "' is required");
        }
        if (deliveryPeriodStart == null || deliveryPeriodEnd == null) {
            throw new InvoiceException("Invoice delivery period is required");
        }
        if (deliveryPeriodStart.isAfter(deliveryPeriodEnd)) {
            throw new InvoiceException("deliveryPeriodStart must not be after deliveryPeriodEnd");
        }
        if (dueDate == null) {
            throw new InvoiceException(
                    "Invoice field '" + TemplateFields.DUE_DATE + "' is required");
        }
        if (currency == null || currency.isBlank()) {
            currency = TemplateFields.DEFAULT_CURRENCY;
        }
        currency = currency.trim().toUpperCase(Locale.ROOT);
        if (currency.length() != 3) {
            throw new InvoiceException(
                    "Invoice field '" + TemplateFields.CURRENCY + "' must be a 3-letter ISO code");
        }
        if (seller == null || buyer == null) {
            throw new InvoiceException("Invoice seller and buyer are required");
        }
        if (lines == null || lines.isEmpty()) {
            throw new InvoiceException("Invoice must contain at least one line");
        }
        if (lines.stream().anyMatch(line -> line == null)) {
            throw new InvoiceException("Invoice lines must not contain null");
        }
        lines = List.copyOf(lines);
        var calculated = InvoiceTotals.calculate(seller, lines);
        if (totals != null && !totals.matches(calculated)) {
            throw new InvoiceException(
                    ("Invoice totals do not match the line items. "
                                    + "JSON says net %s tax %s gross %s; lines sum to net %s tax %s gross %s")
                            .formatted(
                                    totals.net(),
                                    totals.tax(),
                                    totals.gross(),
                                    calculated.net(),
                                    calculated.tax(),
                                    calculated.gross()));
        }
        totals = calculated;
    }

    /** Scalar placeholders for the Writer template, including calculated totals. */
    public Map<String, String> fields() {
        var fields = new LinkedHashMap<String, String>();
        fields.put(TemplateFields.INVOICE_NUMBER, invoiceNumber);
        fields.put(TemplateFields.ISSUE_DATE, issueDate.toString());
        fields.put(TemplateFields.DUE_DATE, dueDate.toString());
        fields.put(TemplateFields.DELIVERY_PERIOD_START, deliveryPeriodStart.toString());
        fields.put(TemplateFields.DELIVERY_PERIOD_END, deliveryPeriodEnd.toString());
        fields.put(TemplateFields.CURRENCY, currency);
        fields.put(TemplateFields.SELLER_NAME, seller.name());
        fields.put(TemplateFields.SELLER_ADDRESS, seller.address());
        fields.put(TemplateFields.SELLER_ZIP, seller.zip());
        fields.put(TemplateFields.SELLER_CITY, seller.city());
        fields.put(TemplateFields.SELLER_COUNTRY, seller.country());
        fields.put(TemplateFields.SELLER_CONTACT, seller.contact());
        fields.put(TemplateFields.SELLER_TAX_ID, seller.taxId());
        fields.put(TemplateFields.SELLER_VAT_ID, seller.vatId() == null ? "" : seller.vatId());
        fields.put(TemplateFields.SELLER_IBAN, seller.iban());
        fields.put(TemplateFields.SELLER_BIC, seller.bic());
        fields.put(TemplateFields.SELLER_SMALL_BUSINESS, Boolean.toString(seller.smallBusiness()));
        fields.put(TemplateFields.BUYER_ID, buyer.id());
        fields.put(TemplateFields.BUYER_NAME, buyer.name());
        fields.put(TemplateFields.BUYER_ADDRESS, buyer.address());
        fields.put(TemplateFields.BUYER_ZIP, buyer.zip());
        fields.put(TemplateFields.BUYER_CITY, buyer.city());
        fields.put(TemplateFields.BUYER_COUNTRY, buyer.country());
        fields.put(TemplateFields.BUYER_CONTACT_NAME, buyer.contactName());
        fields.put(TemplateFields.BUYER_EMAIL, buyer.email());
        fields.put(TemplateFields.NET_TOTAL, money(totals.net()));
        fields.put(TemplateFields.TAX_TOTAL, money(totals.tax()));
        fields.put(TemplateFields.GROSS_TOTAL, money(totals.gross()));
        return fields;
    }

    /** One map per line, using the {@code line.*} placeholder names. */
    public List<Map<String, String>> lineFields() {
        var smallBusiness = seller.smallBusiness();
        return lines.stream().map(line -> lineFields(line, smallBusiness)).toList();
    }

    private static Map<String, String> lineFields(InvoiceLine line, boolean smallBusiness) {
        var fields = new LinkedHashMap<String, String>();
        fields.put(TemplateFields.LINE_QUANTITY, plain(line.quantity()));
        fields.put(TemplateFields.LINE_NAME, line.name());
        fields.put(TemplateFields.LINE_DESCRIPTION, line.description());
        fields.put(TemplateFields.LINE_UNIT_PRICE, line.unitPrice().toPlainString());
        fields.put(TemplateFields.LINE_VAT_PERCENT, plain(line.vatApplied(smallBusiness)));
        fields.put(TemplateFields.LINE_NET, money(line.netAmount()));
        fields.put(TemplateFields.LINE_TAX, money(line.taxAmount(smallBusiness)));
        fields.put(TemplateFields.LINE_GROSS, money(line.grossAmount(smallBusiness)));
        return fields;
    }

    private static String money(BigDecimal value) {
        return InvoiceTotals.money(value).toPlainString();
    }

    private static String plain(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new InvoiceException("Invoice field '" + field + "' is required");
        }
        return value.trim();
    }
}
