package eu.artofcoding.erechnung.domain.impl;

import eu.artofcoding.erechnung.application.Configuration;
import eu.artofcoding.erechnung.domain.zugferd.InboundInvoice;
import eu.artofcoding.erechnung.domain.zugferd.OutboundInvoice;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;

import static eu.artofcoding.erechnung.domain.data.ExcelLookup.Types.INVOICES;
import static eu.artofcoding.erechnung.domain.data.ExcelLookup.numberRange;

public final class Domain {

    private static final Logger LOGGER = LoggerFactory.getLogger(Domain.class);

    private static Path outboundInvoicePdfPath(String invoiceId) {
        var filename = "%s%s.pdf".formatted(numberRange(INVOICES), invoiceId);
        return Configuration.outboundInvoicePath().resolve(filename);
    }

    public void createZugferdPdf(String tenantId, String customerId, String invoiceId) {
        var invoicePdf = outboundInvoicePdfPath(invoiceId);
        var pdfA = eu.artofcoding.erechnung.application.PdfUtils.ensurePdfA(invoicePdf);
        var targetPdf = eu.artofcoding.erechnung.application.IOUtils.changeExtension(invoicePdf, "zugferd.pdf");
        var rechnung = new OutboundInvoice(tenantId, customerId, invoiceId, pdfA, targetPdf);
        rechnung.exportZugferdPdf();
    }

    public void extractZugferdXml(Path invoicePdf) {
        var rechnung = new InboundInvoice(invoicePdf);
        rechnung.extractZugferdXml();
    }

    public void checkZugferdPdf(Path invoicePdf) {
        var rechnung = new InboundInvoice(invoicePdf);
        rechnung.checkZugferdInvoice();
    }

    public void convertPdfToPdfA(Path sourcePdf, Path targetPdf) {
        if (targetPdf == null) {
            targetPdf = eu.artofcoding.erechnung.application.IOUtils.changeExtension(sourcePdf, "pdfa.pdf");
        }
        eu.artofcoding.erechnung.application.PdfUtils.convertToPdfA(sourcePdf, targetPdf);
    }

}
