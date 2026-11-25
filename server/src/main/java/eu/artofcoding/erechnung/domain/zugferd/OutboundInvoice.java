package eu.artofcoding.erechnung.domain.zugferd;

import static eu.artofcoding.erechnung.domain.data.Constants.EN16931_PROFILE;
import static eu.artofcoding.erechnung.domain.data.Constants.SMALL_BUSINESS_EXEMPTION;
import static eu.artofcoding.erechnung.domain.data.Constants.TAX_EXEMPT;
import static eu.artofcoding.erechnung.domain.data.Constants.TAX_STANDARD;
import static eu.artofcoding.erechnung.domain.data.Constants.TAX_ZERO;
import static eu.artofcoding.erechnung.domain.data.Constants.UNIT_PIECE;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.ANZAHL;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.BESCHREIBUNG;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.BEZEICHNUNG_POSITION;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.EINZELPREIS;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.KUNDENR;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.LEISTUNGSZEITRAUM_ENDE;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.LEISTUNGSZEITRAUM_START;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.MWST;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.RECHNUNGSDATUM;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.ZBED_TAGE;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.ZBED_TEXT;
import static eu.artofcoding.erechnung.domain.data.ExcelLookup.Types.INVOICES;
import static eu.artofcoding.erechnung.domain.data.ExcelLookup.customerData;
import static eu.artofcoding.erechnung.domain.data.ExcelLookup.invoiceData;
import static eu.artofcoding.erechnung.domain.data.ExcelLookup.lineItemsData;
import static eu.artofcoding.erechnung.domain.data.ExcelLookup.numberRange;
import static eu.artofcoding.erechnung.domain.data.PaymentDueDate.dueDate;
import static eu.artofcoding.erechnung.domain.data.PaymentDueDate.parseDays;
import static eu.artofcoding.erechnung.domain.data.PaymentDueDate.toDate;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Map;
import org.mustangproject.Invoice;
import org.mustangproject.Item;
import org.mustangproject.Product;
import org.mustangproject.ZUGFeRD.IZUGFeRDExporter;
import org.mustangproject.ZUGFeRD.PDFAConformanceLevel;
import org.mustangproject.ZUGFeRD.Profiles;
import org.mustangproject.ZUGFeRD.ZUGFeRDExporterFromPDFA;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class OutboundInvoice {

    private static final Logger LOGGER = LoggerFactory.getLogger(OutboundInvoice.class);

    private static final String DEFAULT_CREATOR = "erechnung";

    private final Tenant tenant;

    private final String customerId;

    private final String invoiceId;

    private final Path invoicePdf;

    private final Path targetPdf;

    private IZUGFeRDExporter zugferdExporter;

    public OutboundInvoice(
            String tenantId, String customerId, String invoiceId, Path invoicePdf, Path targetPdf) {
        tenant = Tenant.of(tenantId);
        this.customerId = customerId;
        this.invoiceId = invoiceId;
        this.invoicePdf = invoicePdf;
        this.targetPdf = targetPdf;
        requireMatchingCustomer(invoiceId, customerId);
    }

    /**
     * Rejects an invoice whose {@code Rechnungen.KUNDENR} is not the requested customer. The check
     * is a string match on the workbook id, the same match the customer lookup uses.
     */
    public static void requireMatchingCustomer(String invoiceId, String customerId) {
        var invoiceCustomer = invoiceData(invoiceId).get(KUNDENR);
        if (invoiceCustomer == null || !invoiceCustomer.equals(customerId)) {
            throw new IllegalArgumentException(
                    "Invoice %s belongs to customer %s, not %s"
                            .formatted(invoiceId, invoiceCustomer, customerId));
        }
    }

    public void exportZugferdPdf() {
        LOGGER.info(
                "Creating EN 16931 ZUGFeRD for customer {} and invoice {}", customerId, invoiceId);
        initZugferdExporter();
        zugferdExporter
                .setProducer(tenant.name())
                .setCreator(creatorName())
                .setZUGFeRDVersion(2)
                .setProfile(Profiles.getByName(EN16931_PROFILE))
                .setConformanceLevel(PDFAConformanceLevel.BASIC);
        LOGGER.info("Writing ZUGFeRD-PDF {}", targetPdf);
        try {
            zugferdExporter
                    .setTransaction(createInvoice())
                    .export(targetPdf.toAbsolutePath().toString());
        } catch (IOException e) {
            throw new IllegalStateException("Could not write ZUGFeRD PDF " + targetPdf, e);
        } finally {
            try {
                zugferdExporter.close();
            } catch (IOException e) {
                LOGGER.error("Could not close ZUGFeRD exporter", e);
            }
        }
    }

    static String creatorName() {
        var creator = System.getProperty("user.name");
        if (creator == null || creator.isBlank()) {
            return DEFAULT_CREATOR;
        }
        return creator;
    }

    private Invoice createInvoice() {
        requireMatchingCustomer(invoiceId, customerId);
        var customerRow = customerData(customerId);
        var outboundInvoice = invoiceData(invoiceId);
        var invoiceDate =
                ZugferdConverter.parseIsoDate(outboundInvoice.get(RECHNUNGSDATUM), RECHNUNGSDATUM);
        var periodStart =
                ZugferdConverter.parseIsoDate(
                        outboundInvoice.get(LEISTUNGSZEITRAUM_START), LEISTUNGSZEITRAUM_START);
        var periodEnd =
                ZugferdConverter.parseIsoDate(
                        outboundInvoice.get(LEISTUNGSZEITRAUM_ENDE), LEISTUNGSZEITRAUM_ENDE);
        requireServicePeriod(periodStart, periodEnd);
        var due = dueDate(invoiceDate, parseDays(customerRow.get(ZBED_TAGE)), tenant.bundesland());
        var invoice =
                new Invoice()
                        .setNumber(numberRange(INVOICES, tenant.id()) + invoiceId)
                        .setIssueDate(toDate(invoiceDate))
                        .setDetailedDeliveryPeriod(toDate(periodStart), toDate(periodEnd))
                        .setDueDate(toDate(due))
                        .setSender(ZugferdConverter.tenantAsTradeParty(tenant))
                        .setRecipient(
                                ZugferdConverter.customerAsTradeParty(tenant.id(), customerId))
                        .setCurrency("EUR");
        var paymentText = customerRow.get(ZBED_TEXT);
        if (paymentText != null && !paymentText.isBlank()) {
            invoice.setPaymentTermDescription(paymentText);
        }
        lineItemsData(invoiceId).stream()
                .map(this::toLineItem)
                .map(this::toItem)
                .forEachOrdered(invoice::addItem);
        return invoice;
    }

    private LineItem toLineItem(Map<String, String> data) {
        var quantity = decimal(data.get(ANZAHL), ANZAHL);
        var price = decimal(data.get(EINZELPREIS), EINZELPREIS);
        var vat = decimal(data.get(MWST), MWST);
        requireLineAmounts(quantity, price, vat);
        if (tenant.smallBusiness()) {
            return LineItem.of(
                    quantity,
                    data.get(BEZEICHNUNG_POSITION),
                    data.get(BESCHREIBUNG),
                    price,
                    BigDecimal.ZERO,
                    true);
        }
        return LineItem.of(
                quantity,
                data.get(BEZEICHNUNG_POSITION),
                data.get(BESCHREIBUNG),
                price,
                vat,
                false);
    }

    static void requireLineAmounts(BigDecimal quantity, BigDecimal price, BigDecimal vat) {
        if (quantity == null || quantity.signum() <= 0) {
            throw new IllegalArgumentException(ANZAHL + " must be greater than zero");
        }
        if (price == null || price.signum() < 0) {
            throw new IllegalArgumentException(EINZELPREIS + " must not be negative");
        }
        if (vat == null || vat.signum() < 0 || vat.compareTo(new BigDecimal("100")) > 0) {
            throw new IllegalArgumentException(MWST + " must be between 0 and 100");
        }
    }

    static void requireServicePeriod(LocalDate start, LocalDate end) {
        if (start == null || end == null) {
            throw new IllegalArgumentException("LEISTUNGSZEITRAUM is empty");
        }
        if (start.isAfter(end)) {
            throw new IllegalArgumentException(
                    LEISTUNGSZEITRAUM_START + " must not be after " + LEISTUNGSZEITRAUM_ENDE);
        }
    }

    private Item toItem(LineItem lineItem) {
        var product =
                new Product(
                        lineItem.name(), lineItem.description(), UNIT_PIECE, lineItem.vatPercent());
        if (lineItem.exempt()) {
            product.setTaxCategoryCode(TAX_EXEMPT);
            product.setTaxExemptionReason(SMALL_BUSINESS_EXEMPTION);
        } else if (lineItem.vatPercent().signum() == 0) {
            product.setTaxCategoryCode(TAX_ZERO);
        } else {
            product.setTaxCategoryCode(TAX_STANDARD);
        }
        return new Item(product, lineItem.unitPrice(), lineItem.quantity());
    }

    private static BigDecimal decimal(String raw, String field) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException(field + " is empty");
        }
        try {
            return new BigDecimal(raw.trim().replace(',', '.'));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(field + " is not a number: " + raw, e);
        }
    }

    private void initZugferdExporter() {
        try {
            var pdfBinary = Files.readAllBytes(invoicePdf);
            zugferdExporter = new ZUGFeRDExporterFromPDFA().load(pdfBinary);
            zugferdExporter.disableAutoClose(false);
        } catch (IOException e) {
            throw new IllegalStateException("Could not read invoice PDF " + invoicePdf, e);
        }
    }
}
