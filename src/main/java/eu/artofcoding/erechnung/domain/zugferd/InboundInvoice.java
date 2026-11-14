package eu.artofcoding.erechnung.domain.zugferd;

import eu.artofcoding.erechnung.domain.support.IOUtils;
import org.mustangproject.ZUGFeRD.ZUGFeRDImporter;
import org.mustangproject.validator.ZUGFeRDValidator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class InboundInvoice {

    private static final Logger LOGGER = LoggerFactory.getLogger(InboundInvoice.class);

    private final Path invoicePdf;

    public InboundInvoice(Path invoicePdf) {
        this.invoicePdf = invoicePdf;
    }

    /**
     * Writes the embedded CII XML next to the PDF. Returns false when the PDF has no ZUGFeRD data.
     */
    public boolean extractZugferdXml() {
        var importer = openImporter();
        if (!importer.canParse()) {
            LOGGER.error("No ZUGFeRD data found in {}", invoicePdf);
            return false;
        }
        LOGGER.debug("IBAN: {}, Amount: {} {}", importer.getIBAN(), importer.getAmount(), importer.getInvoiceCurrencyCode());
        var xmlPath = IOUtils.changeExtension(invoicePdf, "zugferd.xml");
        try {
            Files.write(xmlPath, importer.getRawXML());
        } catch (IOException e) {
            throw new IllegalStateException("Could not write " + xmlPath, e);
        }
        LOGGER.info("ZUGFeRD XML extracted and saved to {}", xmlPath);
        return true;
    }

    /**
     * Validates PDF/A-3 and the EN 16931 schematron. A failed check is a normal result, not an exception.
     */
    public ValidationOutcome checkZugferdInvoice() {
        var validator = new ZUGFeRDValidator();
        validator.disableNotices();
        String report = validator.validate(invoicePdf.toAbsolutePath().toString());
        var valid = validator.wasCompletelyValid();
        if (valid) {
            LOGGER.info("ZUGFeRD validation passed for {}", invoicePdf);
        } else {
            LOGGER.error("ZUGFeRD validation failed for {}:\n{}", invoicePdf, report);
        }
        return new ValidationOutcome(valid, report == null ? "" : report);
    }

    private ZUGFeRDImporter openImporter() {
        try (var inputStream = Files.newInputStream(invoicePdf)) {
            return new ZUGFeRDImporter(inputStream);
        } catch (IOException e) {
            throw new IllegalStateException("Could not read " + invoicePdf, e);
        }
    }

}
