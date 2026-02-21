package eu.artofcoding.erechnung.domain.zugferd;

import eu.artofcoding.erechnung.application.IOUtils;
import eu.artofcoding.erechnung.domain.data.Constants;
import org.mustangproject.Invoice;
import org.mustangproject.Item;
import org.mustangproject.Product;
import org.mustangproject.ZUGFeRD.IZUGFeRDExporter;
import org.mustangproject.ZUGFeRD.ZUGFeRDExporterFromPDFA;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static eu.artofcoding.erechnung.domain.data.ExcelLookup.Types.INVOICES;
import static eu.artofcoding.erechnung.domain.data.ExcelLookup.*;

public final class OutboundInvoice {

    private static final Logger LOGGER = LoggerFactory.getLogger(OutboundInvoice.class);

    private final String tenantId;

    private Tenant tenant;

    private final String customerId;

    private final String invoiceId;

    private final Path invoicePdf;

    private final Path targetPdf;

    private IZUGFeRDExporter zugferdExporter;

    public OutboundInvoice(String tenantId, String customerId, String invoiceId, Path invoicePdf, Path targetPdf) {
        this.tenantId = tenantId;
        tenant = Tenant.of(tenantId);
        this.customerId = customerId;
        this.invoiceId = invoiceId;
        this.invoicePdf = invoicePdf;
        this.targetPdf = targetPdf;
    }

    private static BigDecimal calcGrossPrice(LineItem lineItem, Item item) {
        var oper = lineItem.vat().divide(BigDecimal.valueOf(100), RoundingMode.CEILING);
        var vatFactor = BigDecimal.valueOf(1).add(oper);
        return item.getPrice().multiply(vatFactor);
    }

    public void exportZugferdPdf() {
        LOGGER.info("Creating ZUGFeRD for customer {} and invoice {}",
                customerId, invoiceId);
        initZugferdExporter();
        zugferdExporter.setProducer(tenant.name())
                .setCreator(System.getProperty("user.name"))
                .setZUGFeRDVersion(2);
        LOGGER.info("Writing ZUGFeRD-PDF {}", targetPdf);
        try {
            zugferdExporter.setTransaction(createInvoice())
                    .export(targetPdf.toAbsolutePath().toString());
        } catch (Exception e) {
            throw new RuntimeException(e);
        } finally {
            try {
                zugferdExporter.close();
            } catch (IOException e) {
                LOGGER.error("", e);
            }
        }
    }

    public void exportZugferdXml() {
        initZugferdExporter();
        LOGGER.debug("Extracting ZUGFeRD-XML");
        var xmlPath = IOUtils.changeExtension(targetPdf, "xml");
        try {
            Files.write(xmlPath, zugferdExporter.getProvider().getXML());
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        LOGGER.info("Saved ZUGFeRD-XML at {}", xmlPath.toAbsolutePath());
    }

    private Invoice createInvoice() {
        var customer = ZugferdConverter.customerAsTradeParty(customerId);
        var outboundInvoice = invoiceData(invoiceId);
        var invoiceDate = ZugferdConverter.parseToDate(outboundInvoice.get("RECHNUNGSDATUM"));
        var deliveryPeriodStart = ZugferdConverter.parseToDate(outboundInvoice.get("LEISTUNGSZEITRAUM START"));
        var deliveryPeriodEnd = ZugferdConverter.parseToDate(outboundInvoice.get("LEISTUNGSZEITRAUM ENDE"));
        var invoice = new Invoice()
                .setNumber(numberRange(INVOICES) + invoiceId)
                .setIssueDate(invoiceDate)
                .setDetailedDeliveryPeriod(deliveryPeriodStart, deliveryPeriodEnd)
                .setDueDate(Constants.TEN_WORKDAYS_LATER_ASDATE)
                .setSender(ZugferdConverter.tenantAsTradeParty(tenant))
                .setRecipient(customer)
                .setCurrency("EUR");
        lineItemsData(invoiceId)
                .stream()
                .map(this::toLineItem)
                .map(this::toItem)
                .forEachOrdered(invoice::addItem);
        // TODO Check invoice data
        //var tc = new TransactionCalculator(invoice); tc.getGrandTotal();
        return invoice;
    }

    private LineItem toLineItem(Map<String, String> data) {
        var quantity = Double.parseDouble(data.get("ANZAHL"));
        var price = Double.parseDouble(data.get("EINZELPREIS"));
        BigDecimal vat;
        if (tenant.smallBusiness()) {
            vat = BigDecimal.ZERO;
        } else {
            vat = BigDecimal.valueOf(Double.parseDouble(data.get("MWST")));
        }
        return LineItem.of(quantity, data.get("BEZEICHNUNG"), data.get("BESCHREIBUNG"), price, vat);
    }

    private Item toItem(LineItem lineItem) {
        var product = new Product(lineItem.name(), lineItem.description(), Constants.UNIT_PIECE, lineItem.vat());
        product.setTaxCategoryCode("S");
        var item = new Item(product, BigDecimal.valueOf(lineItem.einzelpreis()), BigDecimal.valueOf(lineItem.anzahl()));
        item.setGrossPrice(calcGrossPrice(lineItem, item));
        item.setTax(item.getGrossPrice().subtract(item.getPrice()));
        item.setLineTotalAmount(item.getGrossPrice());
        return item;
    }

    private void initZugferdExporter() {
        try {
            var pdfBinary = Files.readAllBytes(invoicePdf);
            zugferdExporter = new ZUGFeRDExporterFromPDFA().load(pdfBinary);
            zugferdExporter.disableAutoClose(false);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

}
