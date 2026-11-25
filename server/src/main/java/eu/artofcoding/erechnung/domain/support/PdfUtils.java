package eu.artofcoding.erechnung.domain.support;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.EnumSet;
import javax.xml.transform.TransformerException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.common.PDMetadata;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.graphics.color.PDOutputIntent;
import org.apache.xmpbox.XMPMetadata;
import org.apache.xmpbox.type.BadFieldValueException;
import org.apache.xmpbox.xml.XmpSerializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.verapdf.features.FeatureExtractorConfig;
import org.verapdf.features.FeatureFactory;
import org.verapdf.gf.foundry.VeraGreenfieldFoundryProvider;
import org.verapdf.metadata.fixer.FixerFactory;
import org.verapdf.metadata.fixer.MetadataFixerConfig;
import org.verapdf.pdfa.flavours.PDFAFlavour;
import org.verapdf.pdfa.results.TestAssertion;
import org.verapdf.pdfa.results.ValidationResult;
import org.verapdf.pdfa.validation.validators.ValidatorConfig;
import org.verapdf.pdfa.validation.validators.ValidatorFactory;
import org.verapdf.processor.ItemProcessor;
import org.verapdf.processor.ProcessorConfig;
import org.verapdf.processor.ProcessorFactory;
import org.verapdf.processor.TaskType;
import org.verapdf.processor.plugins.PluginsCollectionConfig;

/**
 * Converts an ordinary PDF into PDF/A-3B and checks the result with veraPDF. PDF/A-3B is the
 * profile ZUGFeRD 2 / EN 16931 embeds into. Fonts that are not already embedded cannot be repaired
 * here.
 */
public final class PdfUtils {

    private static final Logger LOGGER = LoggerFactory.getLogger(PdfUtils.class);

    private static final String PRODUCER = "eRechnung";

    private static final String STAGE_PREFIX = ".erechnung-pdfa-";

    private static final String STAGE_SUFFIX = ".pdf";

    private static final int MAX_FAILURES = 20;

    private PdfUtils() {
        throw new AssertionError();
    }

    /** Reports whether veraPDF accepts {@code pdf} as PDF/A-3. */
    public static boolean isPdfA3(Path pdf) {
        var result = validate(pdf);
        return result != null && result.isCompliant() && isPdfA3Flavour(result.getPDFAFlavour());
    }

    /**
     * Returns the PDF unchanged when it is already PDF/A-1 or PDF/A-3. Otherwise writes a temporary
     * PDF/A-3B file. The caller deletes that file.
     */
    public static Path ensurePdfA(Path pdf) {
        if (!Files.isRegularFile(pdf)) {
            throw new IllegalArgumentException("PDF not found: " + pdf);
        }
        var existing = validate(pdf);
        if (existing != null
                && existing.isCompliant()
                && isEmbeddableFlavour(existing.getPDFAFlavour())) {
            LOGGER.info("PDF {} is already {}", pdf, existing.getPDFAFlavour());
            return pdf;
        }
        LOGGER.info("PDF {} is not PDF/A-3, converting", pdf);
        try {
            var tempFile = Files.createTempFile("erechnung-pdfa-", ".pdf");
            try {
                convertToPdfA(pdf, tempFile);
            } catch (RuntimeException e) {
                deleteQuietly(tempFile);
                throw e;
            }
            return tempFile;
        } catch (IOException e) {
            throw new IllegalStateException("Failed to convert PDF to PDF/A-3", e);
        }
    }

    /**
     * Replaces {@code target} with a PDF/A-3B conversion of {@code source}. The converted bytes are
     * written beside {@code target} and moved into place only after veraPDF accepts them, so a
     * failed check leaves an existing target unchanged. {@code source} and {@code target} may be
     * the same path; the open source file is not overwritten.
     */
    public static void convertToPdfA(Path source, Path target) {
        if (!Files.isRegularFile(source)) {
            throw new IllegalArgumentException("PDF not found: " + source);
        }
        Path staged = null;
        try {
            staged = stageBeside(target);
            writePdfA3b(source, staged);
            var result = validate(staged);
            if (result == null
                    || !result.isCompliant()
                    || result.getPDFAFlavour() != PDFAFlavour.PDFA_3_B) {
                throw new IllegalStateException(failureMessage(target, result));
            }
            moveIntoPlace(staged, target);
            staged = null;
            LOGGER.info("Wrote PDF/A-3B {}", target);
        } catch (IOException | TransformerException | BadFieldValueException e) {
            throw new IllegalStateException("Error converting PDF to PDF/A-3", e);
        } finally {
            if (staged != null) {
                deleteQuietly(staged);
            }
        }
    }

    private static void writePdfA3b(Path source, Path target)
            throws IOException, TransformerException, BadFieldValueException {
        try (var doc = Loader.loadPDF(source.toFile())) {
            doc.setVersion(1.7f);
            doc.setAllSecurityToBeRemoved(true);
            removeCidSets(doc);
            replaceOutputIntent(doc);
            clearActions(doc);
            writeMetadata(doc);
            var parent = target.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            doc.save(target.toFile());
        }
    }

    private static void removeCidSets(org.apache.pdfbox.pdmodel.PDDocument doc) throws IOException {
        var cidSet = COSName.getPDFName("CIDSet");
        for (var page : doc.getPages()) {
            var resources = page.getResources();
            if (resources == null) {
                continue;
            }
            for (var fontName : resources.getFontNames()) {
                PDFont font = resources.getFont(fontName);
                if (font instanceof PDType0Font type0
                        && type0.getDescendantFont()
                                instanceof org.apache.pdfbox.pdmodel.font.PDCIDFontType2
                        && font.getFontDescriptor() != null) {
                    font.getFontDescriptor().getCOSObject().removeItem(cidSet);
                }
            }
        }
    }

    private static void replaceOutputIntent(org.apache.pdfbox.pdmodel.PDDocument doc)
            throws IOException {
        var catalog = doc.getDocumentCatalog();
        var existing = catalog.getCOSObject().getDictionaryObject(COSName.OUTPUT_INTENTS);
        if (existing instanceof COSArray array) {
            array.clear();
        }
        try (var colorProfile = openSrgbProfile()) {
            var outputIntent = new PDOutputIntent(doc, colorProfile);
            outputIntent.setInfo("sRGB IEC61966-2.1");
            outputIntent.setOutputCondition("sRGB IEC61966-2.1");
            outputIntent.setOutputConditionIdentifier("sRGB IEC61966-2.1");
            outputIntent.setRegistryName("http://www.color.org");
            catalog.addOutputIntent(outputIntent);
        }
    }

    private static InputStream openSrgbProfile() {
        var colorProfile = PdfUtils.class.getClassLoader().getResourceAsStream("sRGB.icc");
        if (colorProfile == null) {
            throw new IllegalStateException("sRGB.icc is missing from the classpath");
        }
        return colorProfile;
    }

    private static void clearActions(org.apache.pdfbox.pdmodel.PDDocument doc) {
        var catalog = doc.getDocumentCatalog().getCOSObject();
        catalog.removeItem(COSName.OPEN_ACTION);
        catalog.removeItem(COSName.AA);
        var markInfo = doc.getDocumentCatalog().getMarkInfo();
        if (markInfo != null) {
            markInfo.setMarked(false);
        }
    }

    private static void writeMetadata(org.apache.pdfbox.pdmodel.PDDocument doc)
            throws IOException, TransformerException, BadFieldValueException {
        var info = doc.getDocumentInformation();
        if (info == null) {
            info = new PDDocumentInformation();
            doc.setDocumentInformation(info);
        }
        if (info.getProducer() == null || info.getProducer().isBlank()) {
            info.setProducer(PRODUCER);
        }
        var xmp = XMPMetadata.createXMPMetadata();
        var pdfaid = xmp.createAndAddPDFAIdentificationSchema();
        pdfaid.setPart(3);
        pdfaid.setConformance("B");
        var dc = xmp.createAndAddDublinCoreSchema();
        if (info.getTitle() != null && !info.getTitle().isBlank()) {
            dc.setTitle(info.getTitle());
        }
        if (info.getAuthor() != null && !info.getAuthor().isBlank()) {
            dc.addCreator(info.getAuthor());
        }
        if (info.getSubject() != null && !info.getSubject().isBlank()) {
            dc.setDescription(info.getSubject());
        }
        var pdfSchema = xmp.createAndAddAdobePDFSchema();
        pdfSchema.setProducer(info.getProducer());
        // ISO 19005-3 clause 6.6.2.3: Keywords in the document info dictionary
        // must be repeated as pdf:Keywords or veraPDF rejects the file.
        if (info.getKeywords() != null && !info.getKeywords().isBlank()) {
            pdfSchema.setKeywords(info.getKeywords());
        }
        var basic = xmp.createAndAddXMPBasicSchema();
        if (info.getCreator() != null && !info.getCreator().isBlank()) {
            basic.setCreatorTool(info.getCreator());
        }
        if (info.getCreationDate() != null) {
            basic.setCreateDate(info.getCreationDate());
        }
        if (info.getModificationDate() != null) {
            basic.setModifyDate(info.getModificationDate());
        }
        var serializer = new XmpSerializer();
        var baos = new ByteArrayOutputStream();
        serializer.serialize(xmp, baos, true);
        var metadata = new PDMetadata(doc);
        metadata.importXMPMetadata(baos.toByteArray());
        doc.getDocumentCatalog().setMetadata(metadata);
    }

    private static ValidationResult validate(Path pdf) {
        VeraGreenfieldFoundryProvider.initialise();
        ValidatorConfig validatorConfig = ValidatorFactory.defaultConfig();
        FeatureExtractorConfig featureConfig = FeatureFactory.defaultConfig();
        PluginsCollectionConfig pluginsConfig = PluginsCollectionConfig.defaultConfig();
        MetadataFixerConfig fixerConfig = FixerFactory.defaultConfig();
        var tasks = EnumSet.of(TaskType.VALIDATE);
        ProcessorConfig processorConfig =
                ProcessorFactory.fromValues(
                        validatorConfig, featureConfig, pluginsConfig, fixerConfig, tasks);
        try (var inputStream = Files.newInputStream(pdf);
                ItemProcessor processor = ProcessorFactory.createProcessor(processorConfig)) {
            var result =
                    processor.process(
                            org.verapdf.processor.reports.ItemDetails.fromValues(
                                    pdf.getFileName().toString()),
                            inputStream);
            return result.getValidationResult();
        } catch (RuntimeException | IOException e) {
            LOGGER.warn("PDF/A validation could not read {}", pdf, e);
            return null;
        }
    }

    private static boolean isPdfA3Flavour(PDFAFlavour flavour) {
        return flavour == PDFAFlavour.PDFA_3_A
                || flavour == PDFAFlavour.PDFA_3_B
                || flavour == PDFAFlavour.PDFA_3_U;
    }

    private static boolean isEmbeddableFlavour(PDFAFlavour flavour) {
        return isPdfA3Flavour(flavour)
                || flavour == PDFAFlavour.PDFA_1_A
                || flavour == PDFAFlavour.PDFA_1_B;
    }

    private static String failureMessage(Path pdf, ValidationResult result) {
        if (result == null) {
            return "PDF/A-3 validation could not read " + pdf;
        }
        var lines = new ArrayList<String>();
        lines.add("PDF is not PDF/A-3B: " + pdf + " (flavour " + result.getPDFAFlavour() + ")");
        var shown = 0;
        for (TestAssertion assertion : result.getTestAssertions()) {
            if (assertion.getStatus() != org.verapdf.pdfa.results.TestAssertion.Status.FAILED) {
                continue;
            }
            lines.add(assertion.getRuleId().getClause() + " " + assertion.getMessage());
            shown++;
            if (shown >= MAX_FAILURES) {
                lines.add("Further PDF/A failures omitted");
                break;
            }
        }
        return String.join(System.lineSeparator(), lines);
    }

    /**
     * Returns a fresh path in the same directory as {@code target}. The conversion is written here
     * while {@code source} is still open, then moved into place after validation, including when
     * both paths are the same file.
     */
    private static Path stageBeside(Path target) throws IOException {
        var directory = target.toAbsolutePath().getParent();
        if (directory == null) {
            directory = Path.of(".").toAbsolutePath();
        }
        Files.createDirectories(directory);
        var staged = Files.createTempFile(directory, STAGE_PREFIX, STAGE_SUFFIX);
        // Reserve a unique name. PDFBox warns when the save target already exists.
        Files.delete(staged);
        return staged;
    }

    private static void moveIntoPlace(Path staged, Path target) throws IOException {
        try {
            Files.move(
                    staged,
                    target,
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(staged, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            LOGGER.warn("Could not delete {}", path, e);
        }
    }
}
