package eu.artofcoding.erechnung.domain.support;

// id: ADR-0002

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.xmpbox.xml.DomXmpParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PdfUtilsTest {

    private static final String KEYWORDS = "Rechnung, ZUGFeRD";

    private static final byte[] PREVIOUS_TARGET = "previous-output".getBytes();

    @TempDir Path tempDir;

    @Test
    @DisplayName("A plain PDF is converted to PDF/A-3B")
    void should_convert_plain_pdf_to_pdfa3b() throws Exception {
        Path nonPdfA = Path.of("server/src/test/resources/EmptyPDF.pdf");
        assertTrue(Files.exists(nonPdfA));
        assertFalse(PdfUtils.isPdfA3(nonPdfA));

        Path target = tempDir.resolve("target-pdfa.pdf");
        PdfUtils.convertToPdfA(nonPdfA, target);
        assertTrue(Files.exists(target));
        assertTrue(PdfUtils.isPdfA3(target));

        Path ensuredAgain = PdfUtils.ensurePdfA(target);
        assertEquals(target, ensuredAgain);
    }

    @Test
    @DisplayName("leaves an existing target unchanged when PDF/A validation fails")
    void should_leave_the_existing_target_unchanged_when_validation_fails() throws Exception {
        var source = pdfWithUnembeddedFont("unembedded.pdf");
        var target = tempDir.resolve("existing.pdf");
        Files.write(target, PREVIOUS_TARGET);

        var error =
                assertThrows(
                        IllegalStateException.class, () -> PdfUtils.convertToPdfA(source, target));

        assertTrue(error.getMessage().startsWith("PDF is not PDF/A-3B"));
        assertArrayEquals(PREVIOUS_TARGET, Files.readAllBytes(target));
        assertEquals(Set.of("unembedded.pdf", "existing.pdf"), fileNames(tempDir));
    }

    @Test
    @DisplayName("does not create the target when PDF/A validation fails")
    void should_not_create_the_target_when_validation_fails() throws Exception {
        var source = pdfWithUnembeddedFont("unembedded.pdf");
        var target = tempDir.resolve("missing.pdf");

        var error =
                assertThrows(
                        IllegalStateException.class, () -> PdfUtils.convertToPdfA(source, target));

        assertTrue(error.getMessage().startsWith("PDF is not PDF/A-3B"));
        assertFalse(Files.exists(target));
        assertEquals(Set.of("unembedded.pdf"), fileNames(tempDir));
    }

    @Test
    @DisplayName("keeps the original bytes when in-place validation fails")
    void should_keep_the_original_bytes_when_in_place_validation_fails() throws Exception {
        var source = pdfWithUnembeddedFont("invoice.pdf");
        var original = Files.readAllBytes(source);

        var error =
                assertThrows(
                        IllegalStateException.class, () -> PdfUtils.convertToPdfA(source, source));

        assertTrue(error.getMessage().startsWith("PDF is not PDF/A-3B"));
        assertArrayEquals(original, Files.readAllBytes(source));
        assertEquals(Set.of("invoice.pdf"), fileNames(tempDir));
    }

    @Test
    @DisplayName("keeps pdf:Keywords when the document info has Keywords")
    void should_keep_pdf_keywords_when_document_info_has_keywords() throws Exception {
        var source = tempDir.resolve("keywords.pdf");
        var target = tempDir.resolve("keywords-pdfa.pdf");
        try (var doc = Loader.loadPDF(Path.of("server/src/test/resources/EmptyPDF.pdf").toFile())) {
            doc.getDocumentInformation().setKeywords(KEYWORDS);
            doc.save(source.toFile());
        }
        assertEquals(KEYWORDS, documentKeywords(source));
        assertNull(xmpKeywords(source));

        PdfUtils.convertToPdfA(source, target);

        assertEquals(KEYWORDS, documentKeywords(target));
        assertEquals(KEYWORDS, xmpKeywords(target));
        assertTrue(PdfUtils.isPdfA3(target));
    }

    @Test
    @DisplayName("converts a PDF onto its own path")
    void should_write_pdfa3b_when_source_and_target_are_the_same_path() throws Exception {
        var pdf = tempDir.resolve("same.pdf");
        Files.copy(Path.of("server/src/test/resources/EmptyPDF.pdf"), pdf);

        PdfUtils.convertToPdfA(pdf, pdf);

        assertTrue(Files.isRegularFile(pdf));
        assertTrue(PdfUtils.isPdfA3(pdf));
        assertEquals(Set.of("same.pdf"), fileNames(tempDir));
    }

    private Path pdfWithUnembeddedFont(String name) throws IOException {
        var path = tempDir.resolve(name);
        try (var doc = new PDDocument()) {
            var page = new PDPage();
            doc.addPage(page);
            try (var contents = new PDPageContentStream(doc, page)) {
                contents.beginText();
                contents.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                contents.newLineAtOffset(72, 720);
                contents.showText("Not embedded");
                contents.endText();
            }
            doc.save(path.toFile());
        }
        return path;
    }

    private static String documentKeywords(Path pdf) throws IOException {
        try (var doc = Loader.loadPDF(pdf.toFile())) {
            return doc.getDocumentInformation().getKeywords();
        }
    }

    private static String xmpKeywords(Path pdf) throws Exception {
        try (var doc = Loader.loadPDF(pdf.toFile())) {
            var metadata = doc.getDocumentCatalog().getMetadata();
            if (metadata == null) {
                return null;
            }
            try (var xmp = metadata.exportXMPMetadata()) {
                var schema = new DomXmpParser().parse(xmp).getAdobePDFSchema();
                return schema == null ? null : schema.getKeywords();
            }
        }
    }

    private static Set<String> fileNames(Path directory) throws IOException {
        try (var paths = Files.list(directory)) {
            return paths.map(path -> path.getFileName().toString()).collect(Collectors.toSet());
        }
    }
}
