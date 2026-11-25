package eu.artofcoding.erechnung.domain.zugferd;

import eu.artofcoding.erechnung.domain.InvoiceException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.mustangproject.validator.ZUGFeRDValidator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Runs the Mustang ZUGFeRD / Factur-X validator on a PDF or an XML file. Notices are kept in the
 * report and do not fail the check. Errors do.
 */
public final class ZugferdValidation {

    private static final Logger LOGGER = LoggerFactory.getLogger(ZugferdValidation.class);

    private static final int MESSAGE_LIMIT = 2000;

    private ZugferdValidation() {
        throw new AssertionError();
    }

    public static void assertValid(Path document) {
        if (document == null || !Files.isRegularFile(document)) {
            throw new InvoiceException("ZUGFeRD document not found: " + document);
        }
        var validator = new ZUGFeRDValidator();
        String report;
        try {
            report = validator.validate(document.toAbsolutePath().toString());
        } catch (RuntimeException e) {
            throw new InvoiceException("ZUGFeRD validation could not be run for " + document, e);
        }
        if (!validator.wasCompletelyValid()) {
            LOGGER.error("ZUGFeRD validation failed for {}: {}", document, report);
            throw new InvoiceException(
                    "ZUGFeRD validation failed for " + document + ": " + summarize(report));
        }
        LOGGER.info("ZUGFeRD validation succeeded for {}", document);
    }

    private static String summarize(String report) {
        if (report == null || report.isBlank()) {
            return "validator returned an empty report";
        }
        var compact = report.replaceAll("\\s+", " ").trim();
        if (compact.length() <= MESSAGE_LIMIT) {
            return compact;
        }
        return compact.substring(0, MESSAGE_LIMIT) + "...";
    }
}
