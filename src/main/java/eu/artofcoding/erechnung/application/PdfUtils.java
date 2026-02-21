package eu.artofcoding.erechnung.application;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.PDMetadata;
import org.apache.pdfbox.pdmodel.graphics.color.PDOutputIntent;
import org.apache.pdfbox.preflight.parser.PreflightParser;
import org.apache.xmpbox.XMPMetadata;
import org.apache.xmpbox.type.BadFieldValueException;
import org.apache.xmpbox.xml.XmpSerializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.xml.transform.TransformerException;
import java.awt.color.ColorSpace;
import java.awt.color.ICC_Profile;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class PdfUtils {

    private static final Logger LOGGER = LoggerFactory.getLogger(PdfUtils.class);

    private PdfUtils() {
        throw new AssertionError();
    }

    public static boolean isPdfA(Path pdf) {
        try (var doc = Loader.loadPDF(pdf.toFile())) {
            var catalog = doc.getDocumentCatalog();
            var metadata = catalog.getMetadata();
            if (metadata == null) {
                return false;
            }

            try (var is = metadata.exportXMPMetadata()) {
                var xmpParser = new org.apache.xmpbox.xml.DomXmpParser();
                var xmpMetadata = xmpParser.parse(is);
                var pdfaId = xmpMetadata.getPDFAIdentificationSchema();
                if (pdfaId == null) {
                    return false;
                }
                // We check for PDF/A-3B which is required for ZUGFeRD 2.x
                // Part should be 3, Conformance B
                return pdfaId.getPart() == 3 && "B".equals(pdfaId.getConformance());
            } catch (Exception e) {
                LOGGER.warn("Failed to parse XMP metadata", e);
                return false;
            }
        } catch (IOException e) {
            LOGGER.error("Failed to parse PDF for validation", e);
            return false;
        }
    }

    public static Path ensurePdfA(Path pdf) {
        if (isPdfA(pdf)) {
            LOGGER.info("PDF {} is already PDF/A compliant", pdf);
            return pdf;
        }
        LOGGER.info("PDF {} is not PDF/A compliant, converting...", pdf);
        try {
            var tempFile = Files.createTempFile("erechnung-pdfa-", ".pdf");
            convertToPdfA(pdf, tempFile);
            return tempFile;
        } catch (IOException e) {
            throw new RuntimeException("Failed to convert PDF to PDF/A", e);
        }
    }

    public static void convertToPdfA(Path source, Path target) {
        try (var doc = Loader.loadPDF(source.toFile())) {
            // Add Output Intent (ICC Profile)
            var iccProfile = ICC_Profile.getInstance(ColorSpace.CS_sRGB);
            try (var iccStream = new ByteArrayInputStream(iccProfile.getData())) {
                var outputIntent = new PDOutputIntent(doc, iccStream);
                outputIntent.setInfo("sRGB IEC61966-2.1");
                outputIntent.setOutputCondition("sRGB IEC61966-2.1");
                outputIntent.setOutputConditionIdentifier("sRGB IEC61966-2.1");
                outputIntent.setRegistryName("http://www.color.org");
                doc.getDocumentCatalog().addOutputIntent(outputIntent);
            }

            // Add Metadata (XMP)
            var xmp = XMPMetadata.createXMPMetadata();
            var pdfaid = xmp.createAndAddPDFAIdentificationSchema();
            pdfaid.setPart(3);
            pdfaid.setConformance("B"); // PDF/A-3B

            var serializer = new XmpSerializer();
            var baos = new ByteArrayOutputStream();
            serializer.serialize(xmp, baos, true);

            var metadata = new PDMetadata(doc);
            metadata.importXMPMetadata(baos.toByteArray());
            doc.getDocumentCatalog().setMetadata(metadata);

            doc.save(target.toFile());
        } catch (IOException | TransformerException | BadFieldValueException e) {
            throw new RuntimeException("Error converting PDF to PDF/A", e);
        }
    }

}
