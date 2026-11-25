package eu.artofcoding.erechnung.domain.impl;

import static eu.artofcoding.erechnung.domain.data.ExcelLookup.Types.INVOICES;
import static eu.artofcoding.erechnung.domain.data.ExcelLookup.numberRange;

import eu.artofcoding.erechnung.domain.support.Configuration;
import eu.artofcoding.erechnung.domain.support.IOUtils;
import eu.artofcoding.erechnung.domain.support.PdfUtils;
import eu.artofcoding.erechnung.domain.zugferd.InboundInvoice;
import eu.artofcoding.erechnung.domain.zugferd.OutboundInvoice;
import eu.artofcoding.erechnung.domain.zugferd.ValidationOutcome;
import eu.artofcoding.erechnung.domain.zugferd.ZugferdValidation;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class Domain {

    private static final Logger LOGGER = LoggerFactory.getLogger(Domain.class);

    private static final Pattern ALPHANUMERIC_PATTERN = Pattern.compile("^[a-zA-Z0-9]+$");

    private static Path outboundInvoicePdfPath(String tenantId, String invoiceId) {
        if (invoiceId == null || !ALPHANUMERIC_PATTERN.matcher(invoiceId).matches()) {
            throw new IllegalArgumentException(
                    "Invalid invoiceId: Potential path traversal attempt");
        }
        var filename = "%s%s.pdf".formatted(numberRange(INVOICES, tenantId), invoiceId);
        Path basePath = Configuration.outboundInvoicePath().toAbsolutePath().normalize();
        Path resolvedPath = basePath.resolve(filename).normalize();
        if (!resolvedPath.startsWith(basePath)) {
            throw new IllegalArgumentException("Resolved path is outside the base directory");
        }
        return resolvedPath;
    }

    /**
     * Embeds an EN 16931 invoice for {@code invoiceId} into the visual PDF {@code {number
     * range}{invoiceId}.pdf} under the configured outbound directory. The target file is replaced
     * only after the staged PDF passes validation. A failure leaves an existing target file
     * unchanged.
     *
     * @return the ZUGFeRD PDF written beside that visual PDF
     */
    public Path createZugferdPdf(String tenantId, String customerId, String invoiceId) {
        OutboundInvoice.requireMatchingCustomer(invoiceId, customerId);
        var invoicePdf = outboundInvoicePdfPath(tenantId, invoiceId);
        if (!Files.isRegularFile(invoicePdf)) {
            throw new IllegalArgumentException("Invoice PDF not found: " + invoicePdf);
        }
        var pdfA = PdfUtils.ensurePdfA(invoicePdf);
        var targetPdf = IOUtils.changeExtension(invoicePdf, "zugferd.pdf");
        Path staging = null;
        try {
            staging = Files.createTempFile("erechnung-zugferd-", ".pdf");
            var rechnung = new OutboundInvoice(tenantId, customerId, invoiceId, pdfA, staging);
            rechnung.exportZugferdPdf();
            publishValidatedPdf(staging, targetPdf);
            staging = null;
        } catch (IOException e) {
            throw new IllegalStateException("Could not write ZUGFeRD PDF " + targetPdf, e);
        } finally {
            deleteQuietly(staging);
            if (!pdfA.equals(invoicePdf)) {
                deleteQuietly(pdfA);
            }
        }
        return targetPdf;
    }

    /**
     * Moves {@code staging} onto {@code target} only when Mustang reports the staged file valid.
     */
    static void publishValidatedPdf(Path staging, Path target) {
        ZugferdValidation.assertValid(staging);
        try {
            var parent = target.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            moveIntoPlace(staging, target);
        } catch (IOException e) {
            throw new IllegalStateException("Could not write ZUGFeRD PDF " + target, e);
        }
    }

    private static void moveIntoPlace(Path staging, Path target) throws IOException {
        try {
            Files.move(
                    staging,
                    target,
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(staging, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void deleteQuietly(Path path) {
        if (path == null) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            LOGGER.warn("Could not delete {}", path, e);
        }
    }

    public boolean extractZugferdXml(Path invoicePdf) {
        return new InboundInvoice(invoicePdf).extractZugferdXml();
    }

    public ValidationOutcome checkZugferdPdf(Path invoicePdf) {
        return new InboundInvoice(invoicePdf).checkZugferdInvoice();
    }

    /**
     * Converts {@code sourcePdf} to PDF/A-3B.
     *
     * @param targetPdf destination, or null to write a sibling file ending in {@code pdfa.pdf}
     * @return the PDF/A file that was written
     */
    public Path convertPdfToPdfA(Path sourcePdf, Path targetPdf) {
        if (targetPdf == null) {
            targetPdf = IOUtils.changeExtension(sourcePdf, "pdfa.pdf");
        }
        PdfUtils.convertToPdfA(sourcePdf, targetPdf);
        return targetPdf;
    }
}
