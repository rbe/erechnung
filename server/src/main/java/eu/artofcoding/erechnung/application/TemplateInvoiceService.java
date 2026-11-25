package eu.artofcoding.erechnung.application;

import eu.artofcoding.erechnung.application.template.LibreOfficeConverter;
import eu.artofcoding.erechnung.application.template.OdtTemplateFiller;
import eu.artofcoding.erechnung.application.template.OdtToPdfConverter;
import eu.artofcoding.erechnung.domain.InvoiceException;
import eu.artofcoding.erechnung.domain.invoice.InvoiceJson;
import eu.artofcoding.erechnung.domain.support.PdfUtils;
import eu.artofcoding.erechnung.domain.zugferd.TemplateZugferdExporter;
import eu.artofcoding.erechnung.domain.zugferd.ZugferdValidation;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * One-shot creation of a validated ZUGFeRD PDF: fill a Writer template from JSON, convert it with
 * LibreOffice, embed Factur-X XML from the same JSON, and validate the result. The Excel command in
 * {@link eu.artofcoding.erechnung.domain.impl.Domain} is unchanged.
 */
public final class TemplateInvoiceService {

    private static final Logger LOGGER = LoggerFactory.getLogger(TemplateInvoiceService.class);

    private final OdtToPdfConverter converter;

    public TemplateInvoiceService() {
        this(new LibreOfficeConverter());
    }

    public TemplateInvoiceService(OdtToPdfConverter converter) {
        if (converter == null) {
            throw new InvoiceException("PDF converter is required");
        }
        this.converter = converter;
    }

    /**
     * Writes {@code output} only after Mustang reports the staged PDF valid. An existing file at
     * {@code output} is left in place when an earlier step fails.
     */
    public void createValidatedZugferdPdf(Path json, Path template, Path output) {
        LOGGER.info("Creating validated ZUGFeRD PDF from {} and {}", json, template);
        if (template == null || !Files.isRegularFile(template)) {
            throw new InvoiceException("Writer template not found: " + template);
        }
        if (output == null) {
            throw new InvoiceException("Output PDF path is required");
        }
        if (Files.isDirectory(output)) {
            throw new InvoiceException("Output PDF path is a directory: " + output);
        }
        var invoice = InvoiceJson.read(json);
        Path filled = null;
        Path visual = null;
        Path pdfA = null;
        Path staging = null;
        try {
            filled = Files.createTempFile("erechnung-template-", ".odt");
            OdtTemplateFiller.fill(template, invoice, filled);
            visual = Files.createTempFile("erechnung-visual-", ".pdf");
            converter.convert(filled, visual);
            pdfA = PdfUtils.ensurePdfA(visual);
            staging = Files.createTempFile("erechnung-zugferd-", ".pdf");
            TemplateZugferdExporter.export(invoice, pdfA, staging);
            ZugferdValidation.assertValid(staging);
            var parent = output.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            moveIntoPlace(staging, output);
            staging = null;
            LOGGER.info("Wrote validated ZUGFeRD PDF {}", output.toAbsolutePath());
        } catch (IOException e) {
            throw new InvoiceException("Could not create ZUGFeRD PDF " + output, e);
        } finally {
            deleteQuietly(filled);
            deleteQuietly(visual);
            if (pdfA != null && !pdfA.equals(visual)) {
                deleteQuietly(pdfA);
            }
            deleteQuietly(staging);
        }
    }

    private static void moveIntoPlace(Path staging, Path output) throws IOException {
        try {
            Files.move(
                    staging,
                    output,
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(staging, output, StandardCopyOption.REPLACE_EXISTING);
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
}
