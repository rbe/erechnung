package eu.artofcoding.erechnung.domain.zugferd;

import eu.artofcoding.erechnung.domain.InvoiceException;
import eu.artofcoding.erechnung.domain.invoice.InvoiceDescription;
import org.mustangproject.ZUGFeRD.IZUGFeRDExporter;
import org.mustangproject.ZUGFeRD.Profiles;
import org.mustangproject.ZUGFeRD.ZUGFeRD2PullProvider;
import org.mustangproject.ZUGFeRD.ZUGFeRDExporterFromPDFA;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Writes Factur-X / ZUGFeRD 2 XML (EN 16931) for a JSON invoice and embeds that
 * XML in a PDF/A-3 file.
 */
public final class TemplateZugferdExporter {

    private static final Logger LOGGER = LoggerFactory.getLogger(TemplateZugferdExporter.class);

    static final String PROFILE = "EN16931";

    private static final String DEFAULT_CREATOR = "erechnung";

    private TemplateZugferdExporter() {
        throw new AssertionError();
    }

    /**
     * XML that {@link #export} embeds. Used to check the invoice without a PDF.
     */
    public static byte[] xml(InvoiceDescription description) {
        var provider = new ZUGFeRD2PullProvider();
        provider.setProfile(Profiles.getByName(PROFILE, 2));
        provider.generateXML(ZugferdInvoiceMapper.toInvoice(description));
        return provider.getXML();
    }

    /**
     * Embeds the invoice XML into {@code sourcePdf}. The source must already be PDF/A-1 or PDF/A-3;
     * Mustang rejects other files before the XML is attached.
     */
    public static void export(InvoiceDescription description, Path sourcePdf, Path targetPdf) {
        if (sourcePdf == null || !Files.isRegularFile(sourcePdf)) {
            throw new InvoiceException("Visual PDF not found: " + sourcePdf);
        }
        if (targetPdf == null) {
            throw new InvoiceException("Output PDF path is required");
        }
        IZUGFeRDExporter exporter = null;
        try {
            var creator = System.getProperty("user.name");
            if (creator == null || creator.isBlank()) {
                creator = DEFAULT_CREATOR;
            }
            exporter = new ZUGFeRDExporterFromPDFA()
                    .ignorePDFAErrors()
                    .load(Files.readAllBytes(sourcePdf));
            exporter.setProducer(description.seller().name())
                    .setCreator(creator)
                    .setZUGFeRDVersion(2)
                    .setProfile(Profiles.getByName(PROFILE, 2));
            exporter.setTransaction(ZugferdInvoiceMapper.toInvoice(description));
            exporter.export(targetPdf.toAbsolutePath().toString());
            LOGGER.info("Embedded ZUGFeRD XML into {}", targetPdf.toAbsolutePath());
        } catch (InvoiceException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            throw new InvoiceException("Failed to embed ZUGFeRD XML into " + targetPdf, e);
        } finally {
            if (exporter != null) {
                try {
                    exporter.close();
                } catch (IOException e) {
                    LOGGER.warn("Could not close ZUGFeRD exporter", e);
                }
            }
        }
    }

}
